package io.github.jabrena.juno.hardware.net;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
import io.github.jabrena.juno.hardware.net.http.HttpMethod;
import io.github.jabrena.juno.hardware.net.http.HttpStatus;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;
import org.jspecify.annotations.Nullable;

/**
 * Wi-Fi provisioning without baking credentials into the firmware, written in plain Java on top of
 * {@link MCU#getWifi()} and the board's native HTTP listener, without a server thread (it adds no intrinsics, and costs
 * nothing in a program that does not call it). {@link #run} scans for the networks around, opens an access point,
 * serves the {@code wifi-setup.html} page on port 80 (a network list filled from the scan, which also accepts a typed
 * name) and joins the network the user submits. The caller must have started {@link Serial} first.
 *
 * <p>On <b>UNO R4 WiFi</b> the whole flow runs on the board: join the access point, open the
 * native access-point address printed over Serial, enter the SSID and password, and the board drops the access point,
 * joins that network and prints its address over {@link Serial}. If the connection fails within
 * {@value #CONNECT_TIMEOUT_MS} ms the access point comes back so the form can be submitted again.
 * {@link #run} keeps the credentials only in RAM; {@link #openAccessPoint} followed by {@link #serve} also saves
 * them to a {@link SecretStore}.
 *
 * <p>Limits: SSID and password are at most {@value #MAX_FIELD} characters each (Juno's runtime
 * strings are small), and the form is plain HTTP, so the password crosses the setup network
 * unencrypted; on UNO R4 WiFi the access point's own WPA2 passphrase is what protects it.
 */
public final class WifiProvisioner {
    /** The clock this class reads; a unit test in this package swaps in {@code mock}. */
    static Clock clock = MCU.getClock();

    /** The radio this class drives; a unit test in this package swaps in a fake. */
    static Wifi wifi = MCU.getWifi();

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int MAX_FIELD = 31;

    /** The secret {@link #serve} stores the joined network's name under. */
    public static final String SSID_KEY = "wifi.ssid";

    /** The secret {@link #serve} stores the joined network's password under. */
    public static final String PASSWORD_KEY = "wifi.password";

    /** The most distinct networks {@code /networks} lists. */
    private static final int MAX_NETWORKS = 16;

    private static final String CONNECTING = "<!doctype html><html><body><h1>Connecting...</h1>"
            + "<p>The board is joining the network. If the setup network comes back, the join failed: try again.</p>"
            + "</body></html>";

    /** The networks the last scan found, one SSID per line, as {@code GET /networks} answers them. */
    private static String networks = "";

    /** The credentials of the network {@link #provision} last joined, until {@link #serve} stores and drops them. */
    private static @Nullable String joinedSsid;

    private static @Nullable String joinedPassword;

    private WifiProvisioner() {
    }

    /**
     * Serves the setup form until credentials are submitted and the board has joined that network. {@code apPassword}
     * is a WPA2 passphrase of at least 8 characters, or empty for an open access point.
     */
    public static void run(String apSsid, String apPassword) {
        int[] address = new int[4];
        openAccessPoint(apSsid, apPassword, address);
        serveUntilJoined(apSsid, apPassword, address);
        forgetJoined();
    }

    /**
     * Scans for the networks around, then opens the setup access point and copies its IPv4 address into
     * {@code address} (four octets, all {@code 0} when the board does not report it), so the caller can show how to
     * reach the form, for example as a QR code, before calling {@link #serve}. The scan runs first because scanning
     * while phones are joined to the access point would interrupt them.
     */
    public static void openAccessPoint(String apSsid, String apPassword, int[] address) {
        scanNetworks();
        startAccessPoint(apSsid, apPassword, address);
    }

    /**
     * Serves the setup form on the access point {@link #openAccessPoint} opened until the board has joined the
     * submitted network, then writes its credentials to {@code store} as {@value #SSID_KEY} and
     * {@value #PASSWORD_KEY}, so a later boot can join without provisioning. A failed join reopens the same access
     * point. Returns whether both secrets were stored; the board stays connected either way.
     */
    public static boolean serve(String apSsid, String apPassword, SecretStore store) {
        byte[] buffer = new byte[MAX_FIELD + 1];
        serveUntilJoined(apSsid, apPassword, new int[4]);
        String ssid = joinedSsid;
        String password = joinedPassword;
        forgetJoined();
        boolean stored = ssid != null && password != null
                && store.write(SSID_KEY, buffer, copyBytes(ssid, buffer)) >= 0
                && store.write(PASSWORD_KEY, buffer, copyBytes(password, buffer)) >= 0;
        for (int i = 0; i < buffer.length; i++) {
            buffer[i] = 0;
        }
        Serial.println(stored ? "Credentials stored" : "Credentials not stored");
        return stored;
    }

    /**
     * Answers {@code GET /} with the setup page (the {@code wifi-setup.html} resource, served from flash),
     * {@code GET /networks} with the scanned SSIDs, and {@code POST /connect} by joining the submitted network.
     */
    private static void serveUntilJoined(String apSsid, String apPassword, int[] address) {
        NativeHttpServer.begin(80);
        byte[] body = new byte[128];
        while (true) {
            int bodyLength = NativeHttpServer.accept(body, body.length);
            if (bodyLength < 0) {
                continue;
            }
            String method = NativeHttpServer.method();
            String path = NativeHttpServer.path();
            if (method.equals(HttpMethod.POST) && path.equals("/connect")) {
                NativeHttpServer.respond(HttpStatus.OK, "text/html", CONNECTING);
                if (provision(body, bodyLength, address)) {
                    return;
                }
                startAccessPoint(apSsid, apPassword, address);
            } else if (method.equals(HttpMethod.GET) && path.equals("/")) {
                NativeHttpServer.respondResource(HttpStatus.OK, "/io/github/jabrena/juno/hardware/net/wifi-setup.html",
                        "text/html");
            } else if (method.equals(HttpMethod.GET) && path.equals("/networks")) {
                NativeHttpServer.respond(HttpStatus.OK, "text/plain", networks);
            } else {
                NativeHttpServer.respond(HttpStatus.NOT_FOUND, "text/plain", "Not found");
            }
        }
    }

    /**
     * Lists the joinable networks the radio hears, strongest first as the scan reports them, once per SSID: hidden
     * networks and names longer than the form accepts are left out, and typing them stays possible.
     */
    private static void scanNetworks() {
        Serial.println("Scanning for networks");
        byte[] name = new byte[MAX_FIELD + 2];
        byte[] seen = new byte[MAX_NETWORKS * (MAX_FIELD + 1)];
        int seenLength = 0;
        int listed = 0;
        int count = wifi.scanNetworks();
        StringBuilder list = new StringBuilder(MAX_NETWORKS * (MAX_FIELD + 1));
        for (int i = 0; i < count && listed < MAX_NETWORKS; i++) {
            int length = wifi.scannedSsid(i, name);
            if (length <= 0 || length > MAX_FIELD || !wifi.scannedJoinable(i)
                    || contains(seen, seenLength, name, length)) {
                continue;
            }
            for (int j = 0; j < length; j++) {
                seen[seenLength + j] = name[j];
                list.append((char) (name[j] & 0xFF));
            }
            seen[seenLength + length] = '\n';
            seenLength = seenLength + length + 1;
            list.append('\n');
            listed = listed + 1;
        }
        networks = list.toString();
        Serial.print("Networks found: ");
        Serial.println(listed);
    }

    /** Whether {@code name[0..length)} is one of the newline-terminated names in {@code seen[0..seenLength)}. */
    private static boolean contains(byte[] seen, int seenLength, byte[] name, int length) {
        int start = 0;
        while (start < seenLength) {
            int end = start;
            while (seen[end] != '\n') {
                end = end + 1;
            }
            if (end - start == length && sameBytes(seen, start, name, length)) {
                return true;
            }
            start = end + 1;
        }
        return false;
    }

    private static boolean sameBytes(byte[] seen, int start, byte[] name, int length) {
        for (int i = 0; i < length; i++) {
            if (seen[start + i] != name[i]) {
                return false;
            }
        }
        return true;
    }

    private static void forgetJoined() {
        joinedSsid = null;
        joinedPassword = null;
    }

    /** Copies {@code text} back to the bytes {@link #copyValue} decoded it from, one byte per character. */
    private static int copyBytes(String text, byte[] buffer) {
        int length = text.length();
        for (int i = 0; i < length; i++) {
            buffer[i] = (byte) text.charAt(i);
        }
        return length;
    }

    private static void startAccessPoint(String apSsid, String apPassword, int[] address) {
        wifi.beginAP(apSsid, apPassword);
        while (wifi.status() != Wifi.STATUS_AP_LISTENING && wifi.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(200);
        }
        int status = wifi.status();
        Serial.print("Access point ready: ");
        Serial.println(apSsid);
        if (status == Wifi.STATUS_AP_LISTENING) {
            printAccessPointAddress(address);
        } else {
            Serial.println("Access point address unavailable from this board");
        }
    }

    /**
     * Joins the network submitted in {@code ssid=...&password=...}; returns whether the board is now connected, and
     * then keeps its credentials for {@link #serve}.
     */
    private static boolean provision(byte[] body, int length, int[] address) {
        StringBuilder ssid = new StringBuilder(32);
        StringBuilder password = new StringBuilder(32);
        int next = skipPast(body, length, 0, '=');
        next = copyValue(body, length, next, ssid);
        next = skipPast(body, length, next, '=');
        copyValue(body, length, next, password);

        Serial.print("Credentials received for: ");
        Serial.println(ssid.toString());
        wifi.begin(ssid.toString(), password.toString());
        int deadline = clock.millis() + CONNECT_TIMEOUT_MS;
        while (wifi.status() != Wifi.STATUS_CONNECTED && clock.millis() < deadline) {
            Delay.millis(250);
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            Serial.println("Connection failed, reopening the setup network");
            return false;
        }
        // ESP32 boards keep the setup network up beside the station until it is ended.
        wifi.endAP();
        printLocalIP(address);
        joinedSsid = ssid.toString();
        joinedPassword = password.toString();
        return true;
    }

    private static void printAccessPointAddress(int[] address) {
        wifi.localIP(address);
        if (isUnset(address)) {
            Serial.println("Access point address unavailable from this board");
            return;
        }
        Serial.print("Open http://");
        printAddress(address);
        Serial.println("/");
    }

    private static boolean isUnset(int[] address) {
        return address[0] == 0 && address[1] == 0 && address[2] == 0 && address[3] == 0;
    }

    private static void printAddress(int[] address) {
        Serial.print(address[0]);
        Serial.print(".");
        Serial.print(address[1]);
        Serial.print(".");
        Serial.print(address[2]);
        Serial.print(".");
        Serial.print(address[3]);
    }

    /** Index just after the next {@code marker} at or beyond {@code from}, or {@code length} when there is none. */
    private static int skipPast(byte[] body, int length, int from, char marker) {
        int i = from;
        while (i < length && body[i] != marker) {
            i = i + 1;
        }
        return i < length ? i + 1 : length;
    }

    /** Appends the URL-decoded value starting at {@code from} up to the next {@code &}; returns the index after it. */
    private static int copyValue(byte[] body, int length, int from, StringBuilder out) {
        int i = from;
        int count = 0;
        while (i < length && body[i] != '&') {
            int c = body[i];
            if (c == '%' && i + 2 < length) {
                c = hexValue(body[i + 1]) * 16 + hexValue(body[i + 2]);
                i = i + 2;
            } else if (c == '+') {
                c = ' ';
            }
            if (count < MAX_FIELD) {
                out.append((char) c);
                count = count + 1;
            }
            i = i + 1;
        }
        return i < length ? i + 1 : length;
    }

    private static int hexValue(int digit) {
        if (digit >= '0' && digit <= '9') {
            return digit - '0';
        }
        if (digit >= 'a' && digit <= 'f') {
            return digit - 'a' + 10;
        }
        if (digit >= 'A' && digit <= 'F') {
            return digit - 'A' + 10;
        }
        return 0;
    }

    private static void printLocalIP(int[] address) {
        wifi.localIP(address);
        Serial.print("Connected. IP: ");
        printAddress(address);
        Serial.println("");
    }
}
