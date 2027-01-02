package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

/**
 * A small HTTP benchmark for any Wi-Fi board (pass {@code -Djuno.board}): {@code /plaintext} writes one byte at a time, {@code /bulk} writes a fixed byte
 * array, and {@code /status} reports request counts and uptime. The response buffers are allocated once at startup so
 * repeated host-side requests measure the HTTP transport rather than request-body construction.
 *
 * @since 0.3.0
 */
public final class HttpServerBenchmark {
    private static final Wifi WIFI = MCU.getWifi();
    private static final Clock CLOCK = MCU.getClock();
    private static final byte[] BULK_BODY = {
        'J', 'u', 'n', 'o', ' ', 'H', 'T', 'T', 'P', ' ', 'b', 'u', 'l', 'k', ' ', 'b', 'e', 'n', 'c', 'h', 'm', 'a', 'r',
        'k', ' ', 'p', 'a', 'y', 'l', 'o', 'a', 'd', '\n'
    };
    private static final byte[] STATUS_BODY = {
        'b', 'e', 'n', 'c', 'h', 'm', 'a', 'r', 'k', ' ', 'a', 'l', 'i', 'v', 'e', '\n'
    };
    private static int plaintextRequests;
    private static int bulkRequests;
    private static int statusRequests;

    private HttpServerBenchmark() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        connectWifi();
        printLocalIp();

        HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
        server.createContext("/plaintext", HttpServerBenchmark::plaintext);
        server.createContext("/bulk", HttpServerBenchmark::bulk);
        server.createContext("/status", HttpServerBenchmark::status);
        server.start();
        Serial.println("Listening on port 80");
        while (true) {
            Delay.millis(5000);
            printHeartbeat();
        }
    }

    private static void plaintext(HttpExchange exchange) throws IOException {
        plaintextRequests++;
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, 7);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write('J');
            output.write('u');
            output.write('n');
            output.write('o');
            output.write('!');
            output.write('\n');
            output.write('\n');
        }
    }

    private static void bulk(HttpExchange exchange) throws IOException {
        bulkRequests++;
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, BULK_BODY.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(BULK_BODY, 0, BULK_BODY.length);
        }
    }

    private static void status(HttpExchange exchange) throws IOException {
        statusRequests++;
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, STATUS_BODY.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(STATUS_BODY, 0, STATUS_BODY.length);
        }
    }

    private static void printHeartbeat() {
        Serial.print("heartbeat uptime_ms=");
        Serial.print(CLOCK.millis());
        Serial.print(" plaintext=");
        Serial.print(plaintextRequests);
        Serial.print(" bulk=");
        Serial.print(bulkRequests);
        Serial.print(" status=");
        Serial.println(statusRequests);
    }

    private static void connectWifi() {
        Serial.println("Starting WiFi");
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        while (WIFI.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(500);
        }
        Serial.println("WiFi connected");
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
