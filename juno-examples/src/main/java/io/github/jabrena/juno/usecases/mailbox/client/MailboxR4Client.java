package io.github.jabrena.juno.usecases.mailbox.client;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * UNO R4 WiFi client for the Portenta mailbox. The Maven build embeds the mailbox CA at
 * {@code /juno/tls/trusted.crt}; the R4 passes it to WiFiS3 as a custom trust anchor instead of reading an SD card.
 * Build this example with {@code -Djuno.tls.trustedCertificate=mailbox-ca.crt}.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoNanoEsp32Board.class})
public final class MailboxR4Client {
    private static final Wifi WIFI = MCU.getWifi();
    private static final URI MAILBOX = URI.create("https://192.168.1.47/actuator/info");
    private static final int MAX_CONNECTION_ATTEMPTS = 30;

    private MailboxR4Client() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        if (!connectWifi()) {
            Serial.println("R4 mailbox client: Wi-Fi connection failed");
            return;
        }
        HttpClient client = HttpClient.newBuilder().sslContext(loadTrust()).build();
        HttpRequest request = HttpRequest.newBuilder(MAILBOX).build();
        while (true) {
            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                Serial.print("R4 mailbox HTTPS status: ");
                Serial.println(response.statusCode());
            } catch (IOException | InterruptedException exception) {
                Serial.print("R4 mailbox HTTPS request failed: ");
                Serial.println(exception.getMessage());
            }
            Delay.millis(10000);
        }
    }

    private static SSLContext loadTrust() throws IOException, GeneralSecurityException {
        try (InputStream certificate = MailboxR4Client.class.getResourceAsStream("/juno/tls/trusted.crt")) {
            if (certificate == null) {
                throw new IOException("embedded Portenta certificate is missing");
            }
            KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            store.setCertificateEntry("mailbox", CertificateFactory.getInstance("X.509")
                    .generateCertificate(certificate));
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(store);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            return context;
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        for (int attempt = 0; attempt < MAX_CONNECTION_ATTEMPTS; attempt++) {
            if (WIFI.status() == Wifi.STATUS_CONNECTED) {
                return true;
            }
            Delay.millis(1000);
        }
        return false;
    }
}
