package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static java.net.HttpURLConnection.HTTP_OK;

/**
 * Board smoke test for serving a classpath resource linked into flash with the JDK {@code HttpServer}. The handler
 * opens the resource with {@code getResourceAsStream} and copies it to the response through one small buffer allocated
 * at startup; the host-side probe requests {@code /flash-test.txt} after the board prints its address, and any other
 * path answers 404.
 *
 * <p>The server dispatches on a virtual thread, so on the UNO R4 WiFi build it with
 * {@code -Djuno.Xss=5120 -Djuno.Xmx=4096}.
 *
 * @since 0.3.0
 */
public final class HttpFlashResource {
    private static final String RESOURCE = "/http/flash-test.txt";
    /** Holds the whole resource, so two requests served at once read the same bytes into it. */
    private static final byte[] BUFFER = new byte[64];

    private static final int[] IP = new int[4];

    private HttpFlashResource() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        serve(MCU.getWifi());
    }

    /**
     * Joins the network named in the secret store with {@code wifi}, then serves the resource for good, printing the
     * address every five seconds so a monitor attached late still finds it. A board whose radio is an add-on calls
     * this with the add-on's {@code Wifi}.
     */
    public static void serve(Wifi wifi) throws IOException {
        connectWifi(wifi);
        HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
        server.createContext("/flash-test.txt", HttpFlashResource::flashResource);
        server.start();
        Serial.println("flash resource listening");
        while (true) {
            printLocalIp(wifi);
            Delay.millis(5000);
        }
    }

    private static void flashResource(HttpExchange exchange) throws IOException {
        try (InputStream resource = HttpFlashResource.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                exchange.sendResponseHeaders(HTTP_NOT_FOUND, -1);
                exchange.getResponseBody().close();
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(HTTP_OK, resource.available());
            try (OutputStream body = exchange.getResponseBody()) {
                int count;
                while ((count = resource.read(BUFFER, 0, BUFFER.length)) > 0) {
                    body.write(BUFFER, 0, count);
                }
            }
        }
    }

    private static void connectWifi(Wifi wifi) {
        Serial.println("Starting WiFi");
        wifi.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        while (wifi.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(500);
        }
        Serial.println("WiFi connected");
    }

    private static void printLocalIp(Wifi wifi) {
        wifi.localIP(IP);
        Serial.print("IP: ");
        Serial.print(IP[0]);
        Serial.print('.');
        Serial.print(IP[1]);
        Serial.print('.');
        Serial.print(IP[2]);
        Serial.print('.');
        Serial.println(IP[3]);
    }
}
