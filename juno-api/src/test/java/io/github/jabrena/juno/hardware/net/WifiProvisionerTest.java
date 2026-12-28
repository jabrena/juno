package io.github.jabrena.juno.hardware.net;

import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
import io.github.jabrena.juno.hardware.net.http.HttpMethod;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.testing.Wire;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Wi-Fi provisioning access point")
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

    private FakeWifi wifi = new FakeWifi();

    @BeforeEach
    void startWithAnIdleBoard() {
        Wire.resetBoard();
        WifiProvisioner.clock = new DeadlineClock();
        wifi = new FakeWifi();
        WifiProvisioner.wifi = wifi;
        NativeHttpServer.reset();
        Serial.reset();
    }

    @Test
    @DisplayName("Serves the setup form on port 80")
    void shouldListenOnPort80() {
        // Given
        wifi.joinOutcomes.add(true);
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(NativeHttpServer.port).isEqualTo(80);
    }

    @Test
    @DisplayName("Serves the Wi-Fi setup form at the root path")
    void shouldServeTheSetupFormAtTheRootPath() {
        // Given
        wifi.joinOutcomes.add(true);
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(NativeHttpServer.responses.get(0).body())
                .isEqualTo("resource:/io/github/jabrena/juno/hardware/net/wifi-setup.html");
        assertThat(NativeHttpServer.responses.get(0).contentType()).isEqualTo("text/html");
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
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.scans).isEqualTo(1);
        assertThat(NativeHttpServer.responses.get(0).contentType()).isEqualTo("text/plain");
        assertThat(NativeHttpServer.responses.get(0).body())
                .isEqualTo("Home Net\nOffice\n" + new String("Café".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.ISO_8859_1) + "\n");
    }

    @Test
    @DisplayName("Scans before the access point opens, so joined phones are not interrupted")
    void shouldScanBeforeOpeningTheAccessPoint() {
        // When
        WifiProvisioner.openAccessPoint("Juno-Setup", "juno1234", new int[4]);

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
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(NativeHttpServer.responses.get(1).body()).contains("Connecting...");
    }

    @Test
    @DisplayName("Joins the network with the decoded credentials")
    void shouldJoinTheNetworkWithTheDecodedCredentials() {
        // Given
        wifi.joinOutcomes.add(true);
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("Home Net|p@ss");
    }

    @Test
    @DisplayName("Opens the setup access point with its name")
    void shouldOpenTheSetupAccessPointWithItsName() {
        // Given
        wifi.joinOutcomes.add(true);
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.accessPointSsid).isEqualTo("Juno-Setup");
    }

    @Test
    @DisplayName("Logs each provisioning step to serial")
    void shouldLogEachProvisioningStepToSerial() {
        // Given
        wifi.joinOutcomes.add(true);
        script(idle(), get("/"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(NativeHttpServer.responses.get(0).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("Answers unknown paths with a Not found body")
    void shouldAnswerUnknownPathsWithANotFoundBody() {
        // Given
        wifi.joinOutcomes.add(true);
        script(get("/missing"), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(NativeHttpServer.responses.get(0).body()).isEqualTo("Not found");
    }

    @Test
    @DisplayName("Tries the join again after a failed attempt")
    void shouldTryTheJoinAgainAfterAFailedAttempt() {
        // Given
        wifi.joinOutcomes.add(false);
        wifi.joinOutcomes.add(true);
        script(post("/connect", FORM_BODY), post("/connect", FORM_BODY));

        // When
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");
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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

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
        WifiProvisioner.run("Juno-Setup", "juno1234");

        // Then
        assertThat(wifi.joins).containsExactly("|");
    }

    @Test
    @DisplayName("Reports the setup access point's address before serving")
    void shouldReportTheAccessPointAddress() {
        // Given
        int[] address = new int[4];

        // When
        WifiProvisioner.openAccessPoint("Juno-Setup", "juno1234", address);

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
        WifiProvisioner.openAccessPoint("Juno-Setup", "juno1234", new int[4]);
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
        WifiProvisioner.openAccessPoint("Juno-Setup", "juno1234", new int[4]);
        boolean stored = WifiProvisioner.serve("Juno-Setup", "juno1234", new MapSecretStore(false));

        // Then
        assertThat(stored).isFalse();
        assertThat(wifi.status()).isEqualTo(Wifi.STATUS_CONNECTED);
        assertThat(Serial.output).contains("Credentials not stored\n");
    }

    /** Scripts the requests the server will receive, in order. */
    private static void script(NativeHttpServer.Request... requests) {
        for (NativeHttpServer.Request request : requests) {
            NativeHttpServer.requests.add(request);
        }
    }

    private static NativeHttpServer.Request idle() {
        return new NativeHttpServer.Request(null, null, null);
    }

    private static NativeHttpServer.Request get(String path) {
        return new NativeHttpServer.Request(HttpMethod.GET, path, "");
    }

    private static NativeHttpServer.Request post(String path, String body) {
        return new NativeHttpServer.Request(HttpMethod.POST, path, body);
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
