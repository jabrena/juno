package io.github.jabrena.juno.hardware.net;

import io.github.jabrena.juno.hardware.net.http.HttpMethod;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.testing.Wire;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Wi-Fi provisioning access point")
// In its own thread: the board's wait loop carries on when interrupted, so only abandoning it ends a hung test.
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class WifiProvisionerTest {
    private static final String FORM_BODY = "ssid=Home+Net&password=p%40ss";
    private static final int CONNECT_TIMEOUT_MS = 15_000;

    /** Advances one connection timeout per reading so failed joins stay deterministic and fast. */
    private static final class DeadlineClock implements Clock {
        private final int increment;
        private int nowMillis;

        private DeadlineClock() {
            this(CONNECT_TIMEOUT_MS);
        }

        private DeadlineClock(int increment) {
            this.increment = increment;
        }

        @Override
        public int millis() {
            int reading = nowMillis;
            nowMillis += increment;
            return reading;
        }

        @Override
        public int micros() {
            return nowMillis * 1_000;
        }
    }

    /** One request the phone sends. */
    private record Request(String method, String path, String body) {
    }

    /** What the setup server answered. */
    private record Response(int status, String contentType, String body) {
    }

    private FakeWifi wifi = new FakeWifi();
    private final List<Response> responses = new CopyOnWriteArrayList<>();
    private Thread phone = new Thread(() -> {
    });

    @BeforeEach
    void startWithAnIdleBoard() throws IOException {
        Wire.resetBoard();
        WifiProvisioner.clock = new DeadlineClock();
        wifi = new FakeWifi();
        WifiProvisioner.port = freePort();
        WifiProvisioner.setupServer = null;
        responses.clear();
        Serial.reset();
    }

    @Test
    @DisplayName("Closes the setup server once the board has joined, so its port is free again")
    void shouldCloseTheSetupServerOnceJoined() throws Exception {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");
        phone.join();

        // Then
        assertThatThrownBy(() -> send(get("/"))).isInstanceOf(ConnectException.class);
        try (ServerSocket next = new ServerSocket(WifiProvisioner.port)) {
            assertThat(next.isBound()).isTrue();
        }
    }

    @Test
    @DisplayName("Ignores a form submitted while an earlier one is being joined")
    void shouldIgnoreAFormSubmittedWhileJoining() {
        // Given
        wifi.joinOutcomes.add(true);
        wifi.duringJoin = () -> responses.add(sendUnchecked(post("/connect", "ssid=Other&password=other")));
        script(post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("Home Net|p@ss");
        assertThat(responses).hasSize(2).allSatisfy(response -> assertThat(response.body()).contains("Connecting..."));
    }

    @Test
    @DisplayName("Answers an empty list when the scan found no network")
    void shouldAnswerAnEmptyNetworkList() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/networks"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(responses.get(0)).isEqualTo(new Response(200, "text/plain", ""));
    }

    @Test
    @DisplayName("Serves the Wi-Fi setup form at the root path")
    void shouldServeTheSetupFormAtTheRootPath() throws IOException {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(responses.get(0).status()).isEqualTo(200);
        try (var page = WifiProvisioner.class.getResourceAsStream("/io/github/jabrena/juno/hardware/net/wifi-setup.html")) {
            assertThat(responses.get(0).body()).isEqualTo(new String(page.readAllBytes(), StandardCharsets.ISO_8859_1));
        }
        assertThat(responses.get(0).contentType()).isEqualTo("text/html");
    }

    @Test
    @DisplayName("Ships the setup page as a standalone resource that lists the scanned networks")
    void shouldShipAStandaloneSetupPage() throws Exception {
        // Given
        String page;
        try (var stream = WifiProvisioner.class.getResourceAsStream("/io/github/jabrena/juno/hardware/net/wifi-setup.html")) {
            assertThat(stream).isNotNull();
            page = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        // Then
        assertThat(page).contains("Wi-Fi setup", "fetch('/networks')", "action=\"/connect\"", "name=\"ssid\"",
                "name=\"password\"");
        assertThat(page.indexOf("name=\"ssid\"")).isLessThan(page.indexOf("name=\"password\""));
        assertThat(page).doesNotContain("http://", "https://");
    }

    @Test
    @DisplayName("Lists each joinable scanned network once, leaving out hidden and over-long names")
    void shouldListTheScannedNetworks() {
        // Given
        wifi.scannedNames.addAll(List.of("Home Net", "", "Office", "Home Net", "Enterprise",
                "x".repeat(32), "Café"));
        wifi.unjoinable.add("Enterprise");
        wifi.joinOutcomes.add(true);
        script(get("/networks"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.scans).isEqualTo(1);
        assertThat(responses.get(0).contentType()).isEqualTo("text/plain");
        assertThat(responses.get(0).body())
                .isEqualTo("Home Net\nOffice\n" + new String("Café".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.ISO_8859_1) + "\n");
    }

    @Test
    @DisplayName("Scans before the access point opens, so joined phones are not interrupted")
    void shouldScanBeforeOpeningTheAccessPoint() {
        // When
        WifiProvisioner.openAccessPoint(wifi, "Juno-Setup", "juno1234", new int[4]);

        // Then
        assertThat(wifi.scans).isEqualTo(1);
        assertThat(Serial.output).containsSubsequence("Scanning for networks\n", "Networks found: ", "0\n",
                "Access point ready: ");
    }

    @Test
    @DisplayName("Answers the connect request while joining the network")
    void shouldAnswerTheConnectRequestWhileJoiningTheNetwork() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(responses.get(1).body()).contains("Connecting...");
    }

    @Test
    @DisplayName("Joins the network with the decoded credentials")
    void shouldJoinTheNetworkWithTheDecodedCredentials() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("Home Net|p@ss");
    }

    @Test
    @DisplayName("Opens the setup access point with its name")
    void shouldOpenTheSetupAccessPointWithItsName() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.accessPointSsid).isEqualTo("Juno-Setup");
    }

    @Test
    @DisplayName("Logs each provisioning step to serial")
    void shouldLogEachProvisioningStepToSerial() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(Serial.output).containsSubsequence("Access point ready: ", "Juno-Setup\n",
                "Open http://", "192", ".", "168", ".", "4", ".", "1", "/\n",
                "Credentials received for: ", "Home Net\n",
                "Connected. IP: ", "192", ".", "168", ".", "1", ".", "42", "\n");
    }

    @Test
    @DisplayName("Answers unknown paths with a not-found status")
    void shouldAnswerUnknownPathsWithANotFoundStatus() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/missing"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(responses.get(0).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("Answers unknown paths with a Not found body")
    void shouldAnswerUnknownPathsWithANotFoundBody() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/missing"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(responses.get(0).body()).isEqualTo("Not found");
    }

    @Test
    @DisplayName("Tries the join again after a failed attempt")
    void shouldTryTheJoinAgainAfterAFailedAttempt() {
        // Given
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("Home Net|p@ss", "Home Net|p@ss");
    }

    @Test
    @DisplayName("Reopens the setup network and reports a failed join")
    void shouldReopenTheSetupNetworkAndReportAFailedJoin() {
        // Given
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(Serial.output).contains("Connection failed, reopening the setup network\n");
    }

    @Test
    @DisplayName("Closes the setup network once the board has joined")
    void shouldCloseTheSetupNetworkOnceJoined() {
        // Given
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.accessPointsEnded).isEqualTo(1);
        assertThat(wifi.status()).isEqualTo(Wifi.STATUS_CONNECTED);
    }

    @Test
    @DisplayName("Keeps the setup network open after a failed join, so the phone can try again")
    void shouldKeepTheSetupNetworkOpenAfterAFailedJoin() {
        // Given
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).hasSize(2);
        assertThat(wifi.accessPointsEnded).as("only the successful join ends it").isEqualTo(1);
    }

    @Test
    @DisplayName("Waits between failed connection attempts until the timeout expires")
    void shouldWaitUntilTheConnectionTimeoutExpires() {
        // Given
        WifiProvisioner.clock = new DeadlineClock(10_000);
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).hasSize(2);
    }

    @Test
    @DisplayName("Waits for the access point to come up")
    void shouldWaitForTheAccessPointToComeUp() {
        // Given
        wifi.warmupReads = 2;
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY));

        // When
        long startedAt = System.nanoTime();
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");
        long elapsedNanos = System.nanoTime() - startedAt;

        // Then
        assertThat(elapsedNanos)
                .as("one 200 ms wait: the loop reads the status twice per pass, so both warm-up reads take one pass")
                .isGreaterThanOrEqualTo(190_000_000L);
    }

    @Test
    @DisplayName("Reports when the access point has no address")
    void shouldReportAnUnavailableAccessPointAddress() {
        // Given
        wifi.accessPointAddress[0] = 0;
        wifi.accessPointAddress[1] = 0;
        wifi.accessPointAddress[2] = 0;
        wifi.accessPointAddress[3] = 0;
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(Serial.output).contains("Access point address unavailable from this board\n");
    }

    @Test
    @DisplayName("Keeps a percent sign that is not followed by two digits and truncates long names")
    void shouldKeepAStrayPercentAndTruncateLongNamesWhenJoining() {
        // Given
        wifi.joinOutcomes.add(true);
        String longName = "x".repeat(40);
        script(post("/connect", "ssid=" + longName + "&password=p%4"));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("x".repeat(31) + "|p%4");
    }

    @Test
    @DisplayName("Logs the truncated network name")
    void shouldLogTheTruncatedNetworkName() {
        // Given
        wifi.joinOutcomes.add(true);
        String longName = "x".repeat(40);
        script(post("/connect", "ssid=" + longName + "&password=p%4"));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(Serial.output).contains("x".repeat(31) + "\n");
    }

    @Test
    @DisplayName("An invalid hex escape decodes to NUL")
    void shouldDecodeAnInvalidHexEscapeToNul() {
        // Given
        wifi.joinOutcomes.add(true);
        script(post("/connect", "ssid=A&password=%zz"));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("A|\u0000");
    }

    @Test
    @DisplayName("A body without fields yields empty credentials")
    void shouldYieldEmptyCredentialsForABodyWithoutFields() {
        // Given
        wifi.joinOutcomes.add(true);
        script(post("/connect", "garbage"));

        // When
        WifiProvisioner.run(wifi, "Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("|");
    }

    @Test
    @DisplayName("Reports the setup access point's address before serving")
    void shouldReportTheAccessPointAddress() {
        // Given
        int[] address = new int[4];

        // When
        WifiProvisioner.openAccessPoint(wifi, "Juno-Setup", "juno1234", address);

        // Then
        assertThat(address).containsExactly(192, 168, 4, 1);
        assertThat(wifi.accessPointSsid).isEqualTo("Juno-Setup");
    }

    @Test
    @DisplayName("Stores the joined network's credentials as wifi.ssid and wifi.password")
    void shouldStoreTheJoinedCredentials() {
        // Given
        MapSecretStore store = new MapSecretStore(true);
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", "ssid=Wrong&password=nope"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.openAccessPoint(wifi, "Juno-Setup", "juno1234", new int[4]);
        boolean stored = WifiProvisioner.serve("Juno-Setup", "juno1234", store);

        // Then
        assertThat(stored).isTrue();
        assertThat(store.values).containsExactlyInAnyOrderEntriesOf(
                Map.of(WifiProvisioner.SSID_KEY, "Home Net", WifiProvisioner.PASSWORD_KEY, "p@ss"));
        assertThat(Serial.output).contains("Credentials stored\n");
    }

    @Test
    @DisplayName("Reports a refused secret-store write but stays connected")
    void shouldReportARefusedStoreWrite() {
        // Given
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY));

        // When
        WifiProvisioner.openAccessPoint(wifi, "Juno-Setup", "juno1234", new int[4]);
        boolean stored = WifiProvisioner.serve("Juno-Setup", "juno1234", new MapSecretStore(false));

        // Then
        assertThat(stored).isFalse();
        assertThat(wifi.status()).isEqualTo(Wifi.STATUS_CONNECTED);
        assertThat(Serial.output).contains("Credentials not stored\n");
    }

    /**
     * Sends the requests one after another from a phone, each form once the board is ready for one. The server answers
     * a form before it takes it, and ignores another one meanwhile, so after each form the phone waits until the board
     * tries to join.
     */
    private void script(Request... requests) {
        FakeWifi board = wifi;
        phone = Thread.startVirtualThread(() -> {
            int forms = 0;
            for (Request request : requests) {
                while (joining()) {
                    pause();
                }
                responses.add(sendUnchecked(request));
                if (request.method().equals(HttpMethod.POST)) {
                    forms++;
                    while (board.joins.size() < forms) {
                        pause();
                    }
                }
            }
        });
    }

    private static boolean joining() {
        SetupServer server = WifiProvisioner.setupServer;
        return server != null && server.formSubmitted();
    }

    /** Sends a request, trying again until the setup server listens. */
    private static Response sendUnchecked(Request request) {
        while (true) {
            try {
                return send(request);
            } catch (ConnectException notListeningYet) {
                pause();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    private static Response send(Request request) throws IOException {
        var connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + WifiProvisioner.port + request.path())
                .toURL().openConnection();
        connection.setRequestMethod(request.method());
        if (request.method().equals(HttpMethod.POST)) {
            connection.setDoOutput(true);
            connection.getOutputStream().write(request.body().getBytes(StandardCharsets.US_ASCII));
        }
        int status = connection.getResponseCode();
        try (var body = status < 400 ? connection.getInputStream() : connection.getErrorStream()) {
            return new Response(status, connection.getContentType(),
                    new String(body.readAllBytes(), StandardCharsets.ISO_8859_1));
        }
    }

    private static void pause() {
        try {
            Thread.sleep(5);
        } catch (InterruptedException interrupted) {
            throw new IllegalStateException(interrupted);
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Request get(String path) {
        return new Request(HttpMethod.GET, path, "");
    }

    private static Request post(String path, String body) {
        return new Request(HttpMethod.POST, path, body);
    }

    /** An in-memory store that accepts or refuses every write. */
    private static final class MapSecretStore implements SecretStore {
        private final boolean accepts;
        final Map<String, String> values = new HashMap<>();

        private MapSecretStore(boolean accepts) {
            this.accepts = accepts;
        }

        @Override
        public int read(String key, byte[] buffer) {
            return -1;
        }

        @Override
        public int write(String key, byte[] value, int length) {
            if (!accepts) {
                return -1;
            }
            values.put(key, new String(value, 0, length, StandardCharsets.UTF_8));
            return length;
        }

        @Override
        public int clear(String key) {
            values.remove(key);
            return 0;
        }

        @Override
        public int clearAll() {
            values.clear();
            return 0;
        }

        @Override
        public @Nullable String getString(String key) {
            return values.get(key);
        }
    }
}
