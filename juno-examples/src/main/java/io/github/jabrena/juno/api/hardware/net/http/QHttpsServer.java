package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static java.net.HttpURLConnection.HTTP_OK;

/**
 * HTTPS on the UNO Q: port 443 answers {@code GET /status} with {@code online} and everything else with 404. The board's
 * Linux side accepts the connections and only carries their bytes; the TLS session, and with it the private key, stay on
 * the microcontroller. Linux has joined the network already, so the program needs no Wi-Fi credentials.
 *
 * <p>The certificate and its key are read at startup from {@code server.crt} and {@code server.key}, both PEM text, in
 * the root of the microSD card of a {@link TftTouchShield}. The key is an unencrypted EC key. Create them once on a
 * computer, and call the server with the certificate it must show:
 * <pre>{@code
 * openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 3650 \
 *   -subj /CN=juno.local -addext subjectAltName=DNS:juno.local -keyout server.key -out server.crt
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.net.http.QHttpsServer -Djuno.board=arduino-uno-q
 * curl --cacert server.crt --resolve juno.local:443:<board address> https://juno.local/status
 * }</pre>
 */
@Board({ArduinoUnoQBoard.class})
public final class QHttpsServer {
    private static final int HTTPS_PORT = 443;
    private static final int PEM_CAPACITY = 2048;
    private static final int HEARTBEAT_INTERVAL_MS = 10000;

    private QHttpsServer() {
    }

    public static void main(String[] args) throws IOException, GeneralSecurityException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);

        SdCard sdCard = new TftTouchShield().getSdCard();
        if (!sdCard.begin()) {
            Serial.println("microSD card not found");
            return;
        }
        SSLContext identity = loadIdentity(sdCard);
        awaitNetwork();

        HttpsServer server = HttpsServer.create(new InetSocketAddress(HTTPS_PORT), 4);
        server.setHttpsConfigurator(new HttpsConfigurator(identity));
        server.createContext("/status", exchange -> send(exchange, HTTP_OK, "online"));
        server.createContext("/", exchange -> send(exchange, HTTP_NOT_FOUND, "not found"));
        server.start();
        while (true) {
            Serial.println("Listening on port 443");
            Delay.millis(HEARTBEAT_INTERVAL_MS);
        }
    }

    /** Linux keeps the credentials and has joined the network already. */
    private static void awaitNetwork() {
        Wifi wifi = MCU.getWifi();
        wifi.begin("", "");
        while (wifi.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(500);
        }
        Serial.println("WiFi connected");
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(status, body.length());
        try (OutputStream output = exchange.getResponseBody()) {
            for (int index = 0; index < body.length(); index++) {
                output.write(body.charAt(index));
            }
        }
    }

    /** Builds the SSL context from {@code server.crt} and {@code server.key} on the card. */
    private static SSLContext loadIdentity(SdCard sdCard) throws IOException, GeneralSecurityException {
        Certificate certificate = loadCertificate(sdCard);
        PrivateKey privateKey = loadPrivateKey(sdCard);
        // This store exists only in memory, so it needs no password.
        char[] password = new char[0];
        KeyStore identity = KeyStore.getInstance("PKCS12");
        identity.load(null, password);
        identity.setKeyEntry("server", privateKey, password, new Certificate[]{certificate});
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(identity, password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(managers.getKeyManagers(), null, null);
        return context;
    }

    private static Certificate loadCertificate(SdCard sdCard) throws IOException, GeneralSecurityException {
        try (InputStream input = sdCard.open("server.crt")) {
            if (input == null) throw new IOException("server.crt is missing");
            return CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
    }

    private static PrivateKey loadPrivateKey(SdCard sdCard) throws IOException, GeneralSecurityException {
        String base64;
        try (InputStream input = sdCard.open("server.key")) {
            if (input == null) throw new IOException("server.key is missing");
            base64 = readPemBody(input);
        }
        byte[] der = Base64.getMimeDecoder().decode(base64);
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    /** The Base64 lines of a PEM file, without its {@code -----BEGIN/END} lines or line breaks. */
    private static String readPemBody(InputStream input) throws IOException {
        StringBuilder pem = new StringBuilder(PEM_CAPACITY);
        int pemLength = 0;
        boolean skipLine = false;
        boolean lineStart = true;
        int value;
        while ((value = input.read()) >= 0) {
            if (value == '\n') {
                skipLine = false;
                lineStart = true;
            } else if (lineStart && value == '-') {
                skipLine = true;
                lineStart = false;
            } else if (!skipLine && value != '\r') {
                if (pemLength == PEM_CAPACITY) throw new IOException("server.key is too long");
                pem.append((char) value);
                pemLength++;
                lineStart = false;
            }
        }
        return pem.toString();
    }
}
