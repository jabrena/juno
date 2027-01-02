package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Joins Wi-Fi through the CoreP4X's Stamp-AddOn C6 and requests a page over HTTPS every ten seconds. The network's name
 * and password come from {@code wifi.ssid} and {@code wifi.password} in the board's secret store. The C6 only has a
 * 2.4 GHz radio, so a 5 GHz network is reported as not found (status 1).
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xHttpsGet {
    private static final int MAX_CONNECTION_ATTEMPTS = 30;

    private CoreP4xHttpsGet() {
    }

    /** Connects once, then repeats the request. */
    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        StampAddOnC6 addOn = new StampAddOnC6();
        while (!addOn.begin()) {
            Serial.println("Stamp-AddOn C6: no answer");
            Delay.millis(5000);
        }
        Wifi wifi = addOn.getWifi();
        if (!connect(wifi)) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://httpbin.org/get")).build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            while (true) {
                get(client, request);
                Delay.millis(10_000);
            }
        }
    }

    private static void get(HttpClient client, HttpRequest request) throws InterruptedException {
        try {
            HttpResponse<String> reply = client.send(request, HttpResponse.BodyHandlers.ofString());
            Serial.print("HTTPS status=");
            Serial.print(reply.statusCode());
            Serial.print(" length=");
            Serial.println(reply.body().length());
        } catch (IOException e) {
            Serial.println("HTTPS request failed");
        }
    }

    private static boolean connect(Wifi wifi) {
        SecretStore secrets = MCU.getSecretStore();
        String ssid = secrets.getString("wifi.ssid");
        String password = secrets.getString("wifi.password");
        if (ssid == null || password == null) {
            Serial.println("wifi.ssid or wifi.password is missing from the secret store");
            return false;
        }
        wifi.begin(ssid, password);
        for (int attempt = 0; attempt < MAX_CONNECTION_ATTEMPTS && wifi.status() != Wifi.STATUS_CONNECTED; attempt++) {
            Delay.millis(1000);
        }
        boolean connected = wifi.status() == Wifi.STATUS_CONNECTED;
        Serial.print(connected ? "Wi-Fi connected, status " : "Wi-Fi connection failed, status ");
        Serial.println(wifi.status());
        return connected;
    }
}
