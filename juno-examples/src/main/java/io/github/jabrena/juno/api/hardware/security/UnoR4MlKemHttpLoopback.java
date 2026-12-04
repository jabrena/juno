package io.github.jabrena.juno.api.hardware.security;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.javax.crypto.KEM;
import io.github.jabrena.juno.javax.crypto.MlKemHttpExchange;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_BAD_METHOD;
import static java.net.HttpURLConnection.HTTP_BAD_REQUEST;
import static java.net.HttpURLConnection.HTTP_OK;

/**
 * UNO R4 diagnostic for an application-layer ML-KEM exchange over the board's HTTP APIs. The board starts an HTTP
 * server, exposes its public key, and decapsulates a 768-byte POST body in the server handler. Plain HTTP and the
 * public-key endpoint are diagnostic only; this is not PQC TLS and
 * the shared secret is not used to encrypt an application payload.
 *
 * <p>After the serial exchange succeeds, use {@code curl http://<board-ip>/pqc/status} to observe the server state.</p>
 */
@Board(ArduinoUnoR4WiFiBoard.class)
public final class UnoR4MlKemHttpLoopback {
    private static final int HTTP_PORT = 80;
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String JSON = "application/json";
    private static final Wifi WIFI = MCU.getWifi();
    private static byte[] serverPublicKey;
    private static byte[] serverPrivateKey;
    private static byte[] serverCiphertext;
    private static byte[] serverSharedSecret;
    private static volatile boolean exchangeComplete;
    private static volatile boolean sharedSecretMatches;
    private static volatile boolean decapsulationPending;

    private UnoR4MlKemHttpLoopback() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Serial.println("ML-KEM HTTP loopback starting");
        Delay.millis(2000);
        if (!connectWifi()) return;

        serverPublicKey = new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES];
        serverPrivateKey = new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES];
        serverCiphertext = new byte[MlKemHttpExchange.CIPHERTEXT_BYTES];
        serverSharedSecret = new byte[KEM.SHARED_SECRET_BYTES];
        int keyPair = KEM.generateKeyPair(KEM.ML_KEM_512, serverPublicKey, serverPrivateKey);
        Serial.print("ML-KEM-512 keypair: ");
        Serial.println(keyPair);

        HttpServer server = HttpServer.create(new InetSocketAddress(HTTP_PORT), 2);
        server.createContext("/pqc/status", UnoR4MlKemHttpLoopback::status);
        server.createContext("/pqc/public-key", UnoR4MlKemHttpLoopback::publicKey);
        server.createContext("/pqc/exchange", UnoR4MlKemHttpLoopback::exchange);
        server.start();
        printLocalIp();
        Serial.println("PQC HTTP loopback listening on port 80");

        int statusTicks = 0;
        while (true) {
            processPendingExchange();
            Delay.millis(100);
            statusTicks = statusTicks + 1;
            if (statusTicks < 50) continue;
            statusTicks = 0;
            Serial.print("PQC HTTP status exchange=");
            Serial.print(exchangeComplete);
            Serial.print(" arenaUsedBytes=");
            Serial.println(MCU.getBoardMemory().arenaUsedBytes());
        }
    }

    private static void exchange(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        int length = readCiphertext(exchange.getRequestBody());
        if (!MlKemHttpExchange.hasCiphertextLength(length)) {
            send(exchange, HTTP_BAD_REQUEST, "{\"error\":\"invalid ciphertext length\"}");
            return;
        }
        send(exchange, 202, "{\"kem\":\"accepted\"}");
        // Publish only after the response is closed. Native ML-KEM must not run while this virtual-thread
        // handler is still inside the HTTP response path and holding the shared carrier.
        decapsulationPending = true;
    }

    private static void processPendingExchange() {
        if (!decapsulationPending) return;
        decapsulationPending = false;
        int decapsulation = MlKemHttpExchange.decapsulate(serverSharedSecret, serverCiphertext, serverPrivateKey);
        sharedSecretMatches = decapsulation == MlKemHttpExchange.SUCCESS;
        exchangeComplete = sharedSecretMatches;
    }

    private static int readCiphertext(InputStream input) throws IOException {
        int offset = 0;
        while (offset < serverCiphertext.length) {
            int read = input.read(serverCiphertext, offset, serverCiphertext.length - offset);
            if (read < 0) return offset;
            offset += read;
        }
        return offset;
    }

    private static void status(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        send(exchange, HTTP_OK, exchangeComplete
                ? "{\"exchange\":\"complete\",\"pqcTls\":false}"
                : "{\"exchange\":\"pending\",\"pqcTls\":false}");
    }

    private static void publicKey(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        exchange.getResponseHeaders().set(CONTENT_TYPE, "application/octet-stream");
        exchange.sendResponseHeaders(HTTP_OK, serverPublicKey.length);
        try (OutputStream output = exchange.getResponseBody()) {
            for (byte value : serverPublicKey) output.write(value & 0xff);
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getResponseHeaders().set(CONTENT_TYPE, JSON);
        exchange.sendResponseHeaders(status, body.length());
        try (OutputStream output = exchange.getResponseBody()) {
            for (int index = 0; index < body.length(); index++) output.write(body.charAt(index));
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        Serial.print(WIFI.status() == Wifi.STATUS_CONNECTED ? "WiFi connected status=" : "WiFi connection failed status=");
        Serial.println(WIFI.status());
        return WIFI.status() == Wifi.STATUS_CONNECTED;
    }

    private static void printLocalIp() {
        int[] ip = new int[4];
        WIFI.localIP(ip);
        Serial.print("IP: ");
        Serial.print(ip[0]);
        Serial.print('.');
        Serial.print(ip[1]);
        Serial.print('.');
        Serial.print(ip[2]);
        Serial.print('.');
        Serial.println(ip[3]);
    }

}
