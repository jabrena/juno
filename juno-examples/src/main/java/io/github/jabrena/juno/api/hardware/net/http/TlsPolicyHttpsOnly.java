package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;

/**
 * TLS policy {@code https-only}: every request is HTTPS and the client follows redirects with
 * {@code Redirect.NORMAL}, the JDK policy that follows a redirect except from {@code https} to {@code http}. The first
 * request is redirected to another HTTPS page and is followed (HTTP 200); the second is redirected to plain HTTP, which
 * the client refuses to follow, so the redirect itself comes back (HTTP 302). The build report prints
 * {@code TLS policy: https-only}. Prints both statuses every 10 seconds at 115200 baud.
 *
 * @since 0.3.0
 */
@Board({AiThinkerEsp32CamBoard.class, ArduinoNanoEsp32Board.class, ArduinoPortentaH7Board.class, ArduinoUnoR4WiFiBoard.class, M5StackCardputerBoard.class, RaspberryPico2WifiBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class})
public final class TlsPolicyHttpsOnly {
    private static final Wifi WIFI = MCU.getWifi();
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final URI TO_HTTPS = URI.create("https://httpbin.org/redirect-to?url=https%3A%2F%2Fexample.com%2F");
    private static final URI TO_HTTP = URI.create("https://httpbin.org/redirect-to?url=http%3A%2F%2Fexample.com%2F");

    private TlsPolicyHttpsOnly() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        boolean ready = connectWifi() && synchronizeTime();
        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest toHttps = HttpRequest.newBuilder(TO_HTTPS).build();
        HttpRequest toHttp = HttpRequest.newBuilder(TO_HTTP).build();
        while (true) {
            Serial.println("TLS policy: https-only");
            if (ready) {
                send(client, toHttps, "https -> https redirect (followed)");
                send(client, toHttp, "https -> http redirect (not followed)");
            } else {
                Serial.println("RESULT: Wi-Fi or SNTP failed");
            }
            Delay.millis(10000);
        }
    }

    private static void send(HttpClient client, HttpRequest request, String label) {
        try {
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            Serial.print(label);
            Serial.print(": HTTP ");
            Serial.println(response.statusCode());
        } catch (IOException exception) {
            Serial.print(label);
            Serial.print(": refused: ");
            Serial.println(exception.getMessage());
        } catch (InterruptedException exception) {
            Serial.print(label);
            Serial.println(": interrupted");
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        return WIFI.status() == Wifi.STATUS_CONNECTED;
    }

    private static boolean synchronizeTime() {
        for (int attempt = 0; attempt < MAX_CONNECTION_ATTEMPTS; attempt++) {
            if (!LocalDateTime.now().equals(LocalDateTime.MIN)) {
                return true;
            }
            Delay.millis(1000);
        }
        return false;
    }
}
