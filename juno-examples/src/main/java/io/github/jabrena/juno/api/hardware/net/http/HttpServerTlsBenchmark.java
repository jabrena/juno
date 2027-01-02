package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * LilyGO HTTPS server benchmark; credentials are embedded by the Maven TLS options.
 *
 * @since 0.3.0
 */
@Board({LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class})
public final class HttpServerTlsBenchmark {
    private static final Wifi WIFI = MCU.getWifi();
    private static final Clock CLOCK = MCU.getClock();
    private static final byte[] STATUS_BODY = {'t', 'l', 's', ' ', 'b', 'e', 'n', 'c', 'h', 'm', 'a', 'r', 'k', '\n'};
    private static int statusRequests;

    private HttpServerTlsBenchmark() {
    }

    public static void main(String[] args) throws IOException, GeneralSecurityException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        connectWifi();
        printLocalIp();

        SSLContext context = loadSslContext();
        HttpsServer server = HttpsServer.create(new InetSocketAddress(443), 4);
        server.setHttpsConfigurator(new HttpsConfigurator(context));
        server.createContext("/status", HttpServerTlsBenchmark::status);
        server.start();
        Serial.println("TLS listening on port 443");
        while (true) {
            Delay.millis(5000);
            Serial.print("tls heartbeat uptime_ms=");
            Serial.print(CLOCK.millis());
            Serial.print(" status=");
            Serial.println(statusRequests);
        }
    }

    private static SSLContext loadSslContext() throws IOException, GeneralSecurityException {
        Certificate certificate;
        try (InputStream input = HttpServerTlsBenchmark.class.getResourceAsStream("/juno/tls/server.crt")) {
            if (input == null) throw new IOException("embedded server.crt is missing");
            certificate = CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
        byte[] der;
        try (InputStream input = HttpServerTlsBenchmark.class.getResourceAsStream("/juno/tls/server.key")) {
            if (input == null) throw new IOException("embedded server.key is missing");
            der = Base64.getMimeDecoder().decode(readPemBody(input));
        }
        KeyStore identity = KeyStore.getInstance("PKCS12");
        char[] password = new char[0];
        identity.load(null, password);
        identity.setKeyEntry("server", KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der)),
                password, new Certificate[]{certificate});
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(identity, password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(managers.getKeyManagers(), null, null);
        return context;
    }

    private static String readPemBody(InputStream input) throws IOException {
        StringBuilder pem = new StringBuilder(2048);
        int value;
        boolean skipLine = false;
        boolean lineStart = true;
        while ((value = input.read()) >= 0) {
            if (value == '\n') {
                skipLine = false;
                lineStart = true;
            } else if (lineStart && value == '-') {
                skipLine = true;
                lineStart = false;
            } else if (!skipLine && value != '\r') {
                pem.append((char) value);
                lineStart = false;
            }
        }
        return pem.toString();
    }

    private static void status(HttpExchange exchange) throws IOException {
        statusRequests++;
        exchange.getResponseHeaders().set("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, STATUS_BODY.length);
        exchange.getResponseBody().write(STATUS_BODY, 0, STATUS_BODY.length);
        exchange.getResponseBody().close();
    }

    private static void connectWifi() {
        Serial.println("Starting WiFi");
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        while (WIFI.status() != Wifi.STATUS_CONNECTED) Delay.millis(500);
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
