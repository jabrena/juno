package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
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
import java.time.LocalDateTime;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

/**
 * TLS policy {@code strict-tls}: HTTPS only, redirects limited to HTTPS, and trust of the program's own, given with
 * {@code HttpClient.Builder.sslContext}: here an SPKI pin checked after the board's normal chain, host name and date
 * checks, the way the JDK adds a pinning trust manager on top of PKI validation. The build report prints
 * {@code TLS policy: strict-tls}. The primary pin is example.com's key as of 2026-12-07; recompute it when the server
 * rotates its key:
 *
 * <pre>{@code
 * openssl s_client -connect example.com:443 -servername example.com </dev/null 2>/dev/null \
 *   | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | base64
 * }</pre>
 *
 * <p>A pin that does not match refuses the connection. Prints the status every 10 seconds at 115200 baud.
 *
 * @since 0.3.0
 */
@Board({AiThinkerEsp32CamBoard.class, ArduinoNanoEsp32Board.class, ArduinoPortentaH7Board.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class})
public final class TlsPolicyStrictTls {
    private static final Wifi WIFI = MCU.getWifi();
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final URI SERVER = URI.create("https://example.com/");
    private static final String PRIMARY_PIN = "AXdNj4O2kjHbyBUU/c0caUTIKEQpis/vd1BYGtai5mg=";
    private static final String BACKUP_PIN = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    private TlsPolicyStrictTls() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        boolean ready = connectWifi() && synchronizeTime();
        HttpClient client = HttpClient.newBuilder()
                .sslContext(pinnedContext())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(SERVER).build();
        while (true) {
            Serial.println("TLS policy: strict-tls");
            if (ready) {
                send(client, request, "https://example.com/ (pinned)");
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

    private static SSLContext pinnedContext() throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(new KeyManager[0], new TrustManager[] {new SpkiPinningTrustManager(PRIMARY_PIN, BACKUP_PIN)},
                null);
        return context;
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
