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
import io.github.jabrena.juno.jdk.net.URI;
import io.github.jabrena.juno.jdk.net.http.HttpClient;
import io.github.jabrena.juno.jdk.net.http.HttpRequest;
import io.github.jabrena.juno.jdk.net.http.HttpResponse;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Reports the highest TLS version accepted by the board's HTTPS client.
 *
 * <p>A successful HTTPS response proves that the Wi-Fi coprocessor negotiated TLS 1.3: the endpoint does not accept
 * TLS 1.2. The board-side client does not expose the negotiated protocol directly, so a failed request can also mean
 * that Wi-Fi, DNS, the certificate clock or the trusted roots are unavailable.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoNanoEsp32Board.class, M5StackCardputerBoard.class,
        AiThinkerEsp32CamBoard.class, RaspberryPico2WifiBoard.class, ArduinoPortentaH7Board.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class})
public final class JdkHttpsTls13 {
    private static final Wifi WIFI = MCU.getWifi();
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final int RESULT_WIFI_FAILED = -1;
    private static final int RESULT_SNTP_FAILED = -2;
    private static final int TLS_12_SUPPORTED = 1;
    private static final int TLS_13_SUPPORTED = 2;
    private static final URI TLS_12_ONLY_URI = URI.create("https://tls-v1-2.testserver.host/");
    private static final URI TLS_13_ONLY_URI = URI.create("https://tls-v1-3.testserver.host/");

    private JdkHttpsTls13() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Serial.println("Juno HTTPS protocol support test");
        printBoard();
        int result = runTest();
        while (true) {
            Delay.millis(5000);
            printResult(result);
        }
    }

    private static int runTest() {
        if (!connectWifi()) return RESULT_WIFI_FAILED;
        if (!synchronizeTime()) return RESULT_SNTP_FAILED;
        int supportedProtocols = 0;
        try (HttpClient client = HttpClient.newHttpClient()) {
            if (testHttps(client, TLS_12_ONLY_URI, "TLS 1.2")) supportedProtocols |= TLS_12_SUPPORTED;
            if (testHttps(client, TLS_13_ONLY_URI, "TLS 1.3")) supportedProtocols |= TLS_13_SUPPORTED;
        }
        return supportedProtocols;
    }

    private static void printResult(int result) {
        switch (result) {
            case RESULT_WIFI_FAILED -> Serial.println("RESULT: Wi-Fi connection failed");
            case RESULT_SNTP_FAILED -> Serial.println("RESULT: SNTP synchronization failed");
            case TLS_12_SUPPORTED | TLS_13_SUPPORTED -> Serial.println("SUPPORT: TLS 1.3 and TLS 1.2");
            case TLS_12_SUPPORTED -> Serial.println("SUPPORT: TLS 1.2 only");
            case TLS_13_SUPPORTED -> Serial.println("SUPPORT: TLS 1.3 only");
            case 0 -> Serial.println("SUPPORT: no HTTPS/TLS 1.2 or TLS 1.3");
            default -> Serial.println("RESULT: unknown test result");
        }
    }

    private static boolean testHttps(HttpClient client, URI uri, String protocol) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri).build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            Serial.print(protocol);
            Serial.print(" handshake succeeded; HTTP status=");
            Serial.println(response.statusCode());
            return true;
        } catch (IOException exception) {
            Serial.print(protocol);
            Serial.println(" handshake failed");
            return false;
        } catch (InterruptedException exception) {
            Serial.print(protocol);
            Serial.println(" request interrupted");
            return false;
        }
    }

    private static void printBoard() {
        switch (MCU.getBoardModel()) {
            case UNO_R4_WIFI -> Serial.println("BOARD: Arduino UNO R4 WiFi");
            case NANO_ESP32 -> Serial.println("BOARD: Arduino Nano ESP32");
            case M5_CARDPUTER -> Serial.println("BOARD: M5Stack Cardputer");
            case M5_CHAIN_CAPTAIN -> Serial.println("BOARD: M5Stack Chain Captain");
            case AI_THINKER_ESP32_CAM -> Serial.println("BOARD: AI Thinker ESP32-CAM");
            case PICO_2_W -> Serial.println("BOARD: Raspberry Pi Pico 2 W");
            case PORTENTA_H7 -> Serial.println("BOARD: Arduino Portenta H7");
            case LILYGO_T_DISPLAY_S3 -> Serial.println("BOARD: LILYGO T-Display-S3");
            default -> Serial.println("BOARD: unsupported test target");
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        if (WIFI.status() == Wifi.STATUS_CONNECTED) {
            Serial.println("wifi connected");
            return true;
        }
        Serial.println("wifi connection failed");
        return false;
    }

    private static boolean synchronizeTime() {
        Serial.println("synchronizing time with SNTP");
        for (int attempt = 0; attempt < MAX_CONNECTION_ATTEMPTS; attempt++) {
            if (!LocalDateTime.now().equals(LocalDateTime.MIN)) {
                Serial.println("time synchronized");
                return true;
            }
            Delay.millis(1000);
        }
        Serial.println("SNTP time synchronization failed");
        return false;
    }
}
