package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.jdk.net.InetSocketAddress;
import io.github.jabrena.juno.jdk.net.httpserver.HttpExchange;
import io.github.jabrena.juno.jdk.net.httpserver.HttpServer;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;

/**
 * Board smoke test for serving a linked classpath resource through the public HTTP API. The resource is served directly
 * from flash; the host-side probe requests {@code /flash-test.txt} after the board prints its address.
 */
public final class HttpFlashResource {
    private static final Wifi WIFI = MCU.getWifi();

    private HttpFlashResource() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        connectWifi();
        printLocalIp();
        HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
        server.createContext("/", HttpFlashResource::handle);
        server.start();
        Serial.println("flash resource listening");
        while (true) {
            Delay.millis(10);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestURI().getPath().equals("/flash-test.txt")) {
            sendNotFound(exchange);
            return;
        }
        HttpServer.respondResource(200, "/http/flash-test.txt", "text/plain");
    }

    private static void sendNotFound(HttpExchange exchange) throws IOException {
        HttpServer.respond(404, "text/plain", "not found");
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
