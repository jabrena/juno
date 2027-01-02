package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.javax.net.ssl.SpkiPinningTrustManager;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

/**
 * Demonstrates HTTPS certificate pinning. Replace the two example values with the base64 SHA-256 digests of the
 * server certificate's DER SubjectPublicKeyInfo, keeping both during a planned certificate rotation. The board's own
 * roots still check the chain, hostname and validity dates before the pin check, so the context holds only the pinning
 * trust manager: adding one from an empty {@code KeyStore} would ask the board to trust no roots at all, and the
 * request would fail before any pin is compared. Prints the status, or why the connection was refused, every 30
 * seconds at 115200 baud.
 *
 * @since 0.3.0
 */
@Board({ArduinoNanoEsp32Board.class, AiThinkerEsp32CamBoard.class, ArduinoPortentaH7Board.class})
public final class HttpsSpkiPinning {
    private static final Wifi WIFI = MCU.getWifi();
    private static final String PRIMARY_PIN = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    private static final String BACKUP_PIN = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        if (!connectWifi()) return;

        SSLContext context = createSslContext();
        HttpClient client = HttpClient.newBuilder().sslContext(context).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://example.com/")).build();
        while (true) {
            try {
                int status = client.send(request, HttpResponse.BodyHandlers.ofByteArray()).statusCode();
                Serial.print("SPKI pinning status: ");
                Serial.println(status);
            } catch (IOException exception) {
                Serial.print("SPKI pinning rejected the connection: ");
                Serial.println(exception.getMessage());
            }
            Delay.millis(30000);
        }
    }

    private static SSLContext createSslContext() throws Exception {
        SpkiPinningTrustManager pinning = new SpkiPinningTrustManager(PRIMARY_PIN, BACKUP_PIN);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(new KeyManager[0], new TrustManager[] {pinning}, null);
        return context;
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < 30) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        if (WIFI.status() == Wifi.STATUS_CONNECTED) {
            Delay.millis(2000);
            Serial.println("wifi connected");
            return true;
        }
        Serial.println("wifi connection failed");
        return false;
    }
}
