package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Board smoke test for serving a linked classpath resource directly from flash. The response body never enters a Java
 * byte buffer; the host-side probe requests {@code /flash-test.txt} after the board prints its address.
 */
public final class HttpFlashResource {
    private static final Wifi WIFI = MCU.getWifi();
    private static final byte[] REQUEST_BODY = new byte[8];

    private HttpFlashResource() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        connectWifi();
        printLocalIp();
        NativeHttpServer.begin(80, 4);
        Serial.println("flash resource listening");
        while (true) {
            if (NativeHttpServer.accept(REQUEST_BODY, REQUEST_BODY.length) >= 0) {
                if (NativeHttpServer.path().equals("/flash-test.txt")) {
                    NativeHttpServer.respondResource(200, "/http/flash-test.txt", "text/plain");
                } else {
                    NativeHttpServer.respond(404, "text/plain", "not found");
                }
            }
            Delay.millis(10);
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
