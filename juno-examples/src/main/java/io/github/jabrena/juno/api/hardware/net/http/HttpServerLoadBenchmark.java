package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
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
 * An HTTP server load benchmark: {@code /plaintext}, {@code /bulk} and {@code /status} match
 * {@link HttpServerBenchmark}, {@code /large} writes a 4 KiB body in one call, and 32 extra contexts
 * ({@code /route/00} to {@code /route/31}) make route dispatch scan a realistic table. Every buffer is allocated once
 * at startup.
 *
 * @since 0.3.0
 */
public final class HttpServerLoadBenchmark {
    private static final Wifi WIFI = MCU.getWifi();
    private static final Clock CLOCK = MCU.getClock();
    private static final int LARGE_SIZE = 4096;
    private static final byte[] LARGE_BODY = new byte[LARGE_SIZE];
    private static final byte[] BULK_BODY = {
        'J', 'u', 'n', 'o', ' ', 'H', 'T', 'T', 'P', ' ', 'b', 'u', 'l', 'k', ' ', 'b', 'e', 'n', 'c', 'h', 'm', 'a', 'r',
        'k', ' ', 'p', 'a', 'y', 'l', 'o', 'a', 'd', '\n'
    };
    private static final byte[] STATUS_BODY = {
        'b', 'e', 'n', 'c', 'h', 'm', 'a', 'r', 'k', ' ', 'a', 'l', 'i', 'v', 'e', '\n'
    };
    private static int requests;

    private HttpServerLoadBenchmark() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        for (int i = 0; i < LARGE_SIZE; i++) {
            LARGE_BODY[i] = (byte) ('a' + (i % 26));
        }
        connectWifi();
        printLocalIp();

        HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
        server.createContext("/plaintext", HttpServerLoadBenchmark::plaintext);
        server.createContext("/bulk", HttpServerLoadBenchmark::bulk);
        server.createContext("/status", HttpServerLoadBenchmark::status);
        server.createContext("/large", HttpServerLoadBenchmark::large);
        registerRoutes(server, HttpServerLoadBenchmark::status);
        server.start();
        Serial.println("Listening on port 80");
        while (true) {
            Delay.millis(5000);
            Serial.print("heartbeat uptime_ms=");
            Serial.print(CLOCK.millis());
            Serial.print(" requests=");
            Serial.println(requests);
        }
    }

    private static void registerRoutes(HttpServer server, HttpHandler handler) {
        server.createContext("/route/00", handler);
        server.createContext("/route/01", handler);
        server.createContext("/route/02", handler);
        server.createContext("/route/03", handler);
        server.createContext("/route/04", handler);
        server.createContext("/route/05", handler);
        server.createContext("/route/06", handler);
        server.createContext("/route/07", handler);
        server.createContext("/route/08", handler);
        server.createContext("/route/09", handler);
        server.createContext("/route/10", handler);
        server.createContext("/route/11", handler);
        server.createContext("/route/12", handler);
        server.createContext("/route/13", handler);
        server.createContext("/route/14", handler);
        server.createContext("/route/15", handler);
        server.createContext("/route/16", handler);
        server.createContext("/route/17", handler);
        server.createContext("/route/18", handler);
        server.createContext("/route/19", handler);
        server.createContext("/route/20", handler);
        server.createContext("/route/21", handler);
        server.createContext("/route/22", handler);
        server.createContext("/route/23", handler);
        server.createContext("/route/24", handler);
        server.createContext("/route/25", handler);
        server.createContext("/route/26", handler);
        server.createContext("/route/27", handler);
        server.createContext("/route/28", handler);
        server.createContext("/route/29", handler);
        server.createContext("/route/30", handler);
        server.createContext("/route/31", handler);
    }

    private static void plaintext(HttpExchange exchange) throws IOException {
        requests++;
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
        write(exchange, BULK_BODY);
    }

    private static void status(HttpExchange exchange) throws IOException {
        write(exchange, STATUS_BODY);
    }

    private static void large(HttpExchange exchange) throws IOException {
        write(exchange, LARGE_BODY);
    }

    private static void write(HttpExchange exchange, byte[] body) throws IOException {
        requests++;
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body, 0, body.length);
        }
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
