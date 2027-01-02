package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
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
import io.github.jabrena.juno.hardware.net.WifiProvisioner;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_BAD_METHOD;
import static java.net.HttpURLConnection.HTTP_INTERNAL_ERROR;
import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static java.net.HttpURLConnection.HTTP_OK;

/**
 * Wi-Fi settings for a device that leaves its maker's desk. With no network saved, or when the saved one cannot be
 * joined, the board opens the access point {@value #SETUP_SSID} (passphrase {@value #SETUP_PASSWORD}) and
 * {@link WifiProvisioner} saves the network picked on a phone in the board's secret store. On that network the board
 * then serves {@code /wifi}, whose button forgets the network and restarts the board with {@link MCU#reboot(int)}, so
 * it can be set up somewhere else.
 *
 * <p>Anyone on the same network can press that button: a product should ask for a password first. On the UNO R4 WiFi
 * build it with {@code -Djuno.Xss=5120 -Djuno.Xmx=4096}, which the server's thread needs.
 *
 * @since 0.3.0
 */
@Board({AiThinkerEsp32CamBoard.class, ArduinoNanoEsp32Board.class, ArduinoPortentaH7Board.class, ArduinoUnoR4WiFiBoard.class, LilygoTDisplayS3Board.class, M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, RaspberryPico2WifiBoard.class})
public final class WifiManager {
    private static final String SETUP_SSID = "Juno-Setup";
    private static final String SETUP_PASSWORD = "setup-juno";
    private static final int JOIN_ATTEMPTS = 30;
    /** Long enough for the answer to reach the browser before the board goes away. */
    private static final int REBOOT_DELAY_MS = 1500;

    private static final String SETTINGS_PAGE = """
            <!doctype html>
            <html>
            <head><meta name="viewport" content="width=device-width"><title>Wi-Fi settings</title></head>
            <body>
            <h1>Wi-Fi settings</h1>
            <p>Forget the current network to set up this board somewhere else.</p>
            <form method="post" action="/wifi"><button>Forget Wi-Fi and restart</button></form>
            </body>
            </html>
            """;

    private final Wifi wifi;
    private final SecretStore store = MCU.getSecretStore();
    private final int[] address = new int[4];

    private WifiManager(Wifi wifi) {
        this.wifi = wifi;
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        run(MCU.getWifi());
    }

    /** Runs the manager for good on {@code wifi}, for a board whose radio is an add-on. */
    public static void run(Wifi wifi) throws IOException {
        new WifiManager(wifi).manage();
    }

    private void manage() throws IOException {
        if (!joinSavedNetwork()) {
            WifiProvisioner.openAccessPoint(wifi, SETUP_SSID, SETUP_PASSWORD, address);
            if (!WifiProvisioner.serve(SETUP_SSID, SETUP_PASSWORD, store)) {
                Serial.println("Connected, but the next restart will ask for the network again");
            }
        }
        HttpServer server = HttpServer.create(new InetSocketAddress(80), 0);
        server.createContext("/", this::answer);
        server.start();
        while (true) {
            printSettingsAddress();
            Delay.millis(5000);
        }
    }

    private boolean joinSavedNetwork() {
        String ssid = store.getString(WifiProvisioner.SSID_KEY);
        String password = store.getString(WifiProvisioner.PASSWORD_KEY);
        if (ssid == null || password == null) {
            Serial.println("No saved network");
            return false;
        }
        Serial.println("Joining the saved network");
        wifi.begin(ssid, password);
        for (int attempt = 0; attempt < JOIN_ATTEMPTS && wifi.status() != Wifi.STATUS_CONNECTED; attempt++) {
            Delay.millis(500);
        }
        return wifi.status() == Wifi.STATUS_CONNECTED;
    }

    private void answer(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!exchange.getRequestURI().toString().equals("/wifi")) {
            send(exchange, HTTP_NOT_FOUND, "text/plain", "Page not found");
        } else if (method.equals("GET")) {
            send(exchange, HTTP_OK, "text/html", SETTINGS_PAGE);
        } else if (method.equals("POST")) {
            forgetNetwork(exchange);
        } else {
            send(exchange, HTTP_BAD_METHOD, "text/plain", "Use GET or POST");
        }
    }

    private void forgetNetwork(HttpExchange exchange) throws IOException {
        int password = store.clear(WifiProvisioner.PASSWORD_KEY);
        int ssid = store.clear(WifiProvisioner.SSID_KEY);
        if (password < 0 || ssid < 0) {
            send(exchange, HTTP_INTERNAL_ERROR, "text/plain", "The network could not be forgotten. Try again.");
            return;
        }
        try {
            send(exchange, HTTP_OK, "text/plain", "Network forgotten. The board is restarting: join " + SETUP_SSID + ".");
        } finally {
            // The network is already forgotten, even if the phone has hung up.
            Serial.println("Network forgotten, restarting");
            MCU.reboot(REBOOT_DELAY_MS);
        }
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, body.length());
        try (OutputStream output = exchange.getResponseBody()) {
            for (int index = 0; index < body.length(); index++) {
                output.write(body.charAt(index));
            }
        }
    }

    private void printSettingsAddress() {
        wifi.localIP(address);
        Serial.print("Wi-Fi settings: http://");
        for (int part = 0; part < address.length; part++) {
            if (part > 0) {
                Serial.print(".");
            }
            Serial.print(address[part]);
        }
        Serial.println("/wifi");
    }
}
