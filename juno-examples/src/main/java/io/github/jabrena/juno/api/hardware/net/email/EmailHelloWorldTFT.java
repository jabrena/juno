package io.github.jabrena.juno.api.hardware.net.email;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.email.Pop3Client;
import io.github.jabrena.juno.hardware.net.email.Smtp;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Touch-screen version of {@link EmailHelloWorldLCD}. After Wi-Fi connects, a tap sends a
 * plain-text message over implicit TLS and verifies delivery by polling the POP3S inbox count.
 * Progress and the final result are shown on the ELEGOO 2.8" TFT touch shield and logged to
 * Serial.
 *
 * @since 0.1.0
 */
@Board(ArduinoUnoR4WiFiBoard.class)
public final class EmailHelloWorldTFT {
    private static final Wifi WIFI = MCU.getWifi();

    private static final int POP3_PORT = 995;
    private static final int SMTP_PORT = 465;
    private static final int CONNECT_RETRY_ATTEMPTS = 5;
    private static final int CONNECT_RETRY_DELAY_SECONDS = 2;
    private static final int DELIVERY_POLL_ATTEMPTS = 12;
    private static final int DELIVERY_POLL_DELAY_SECONDS = 5;
    private static final int TOUCH_POLL_MILLIS = 50;

    private static final int MARGIN = 12;
    private static final int HEADER_HEIGHT = 42;
    private static final int STATUS_Y = 62;
    private static final int BEFORE_Y = 104;
    private static final int SEND_Y = 140;
    private static final int AFTER_Y = 176;
    private static final int HINT_Y = 214;

    private EmailHelloWorldTFT() {
    }

    public static void main(String[] args) {
        TftTouchShield tft = new TftTouchShield();
        Serial.begin(BaudRate.BAUD_115200);
        tft.setRotation(TftTouchShield.LANDSCAPE);
        drawFrame(tft);

        showStatus(tft, "Connecting WiFi", TftTouchShield.YELLOW);
        connectWifi();
        showPrompt(tft);
        waitForTap(tft);
        sendAndVerify(tft);

        while (true) {
            Delay.seconds(1);
        }
    }

    private static void drawFrame(TftTouchShield tft) {
        tft.fillScreen(TftTouchShield.BLACK);
        tft.fillRect(0, 0, tft.width(), HEADER_HEIGHT, TftTouchShield.NAVY);
        tft.setTextSize(2);
        tft.setTextColor(TftTouchShield.WHITE, TftTouchShield.NAVY);
        tft.setCursor(MARGIN, 12);
        tft.print("Email Hello World");
    }

    private static void showPrompt(TftTouchShield tft) {
        clearBody(tft);
        showStatus(tft, "Ready to send", TftTouchShield.GREEN);
        showLine(tft, HINT_Y, "Tap screen to send", TftTouchShield.CYAN);
    }

    private static void sendAndVerify(TftTouchShield tft) {
        clearBody(tft);
        showStatus(tft, "Checking inbox...", TftTouchShield.YELLOW);
        int before = pollMessageCount();
        showValue(tft, BEFORE_Y, "Before: ", before, TftTouchShield.WHITE);
        Serial.print("Inbox count before send: ");
        Serial.println(before);

        showLine(tft, SEND_Y, "Sending...", TftTouchShield.YELLOW);
        int sent = Smtp.sendTls(
                MCU.getSecretStore().getString("smtp.host"), SMTP_PORT,
                MCU.getSecretStore().getString("smtp.username"), MCU.getSecretStore().getString("smtp.password"),
                MCU.getSecretStore().getString("smtp.username"), MCU.getSecretStore().getString("smtp.username"),
                "Hello World", "Hello World");
        Serial.print("Smtp.sendTls: ");
        Serial.println(sent);

        if (sent != 0) {
            showValue(tft, SEND_Y, "Send error: ", sent, TftTouchShield.RED);
            showStatus(tft, "Delivery failed", TftTouchShield.RED);
            return;
        }

        showLine(tft, SEND_Y, "Sent, verifying...", TftTouchShield.CYAN);
        int after = awaitDelivery(tft, before);
        showValue(tft, AFTER_Y, "After: ", after, TftTouchShield.WHITE);
        if (after > before) {
            showStatus(tft, "Delivery confirmed", TftTouchShield.GREEN);
        } else {
            showStatus(tft, "Delivery not seen", TftTouchShield.ORANGE);
        }
    }

    private static int awaitDelivery(TftTouchShield tft, int before) {
        int after = before;
        for (int attempt = 0; attempt < DELIVERY_POLL_ATTEMPTS; attempt++) {
            Delay.seconds(DELIVERY_POLL_DELAY_SECONDS);
            after = Pop3Client.messageCount(
                    MCU.getSecretStore().getString("smtp.host"), POP3_PORT,
                    MCU.getSecretStore().getString("smtp.username"), MCU.getSecretStore().getString("smtp.password"));
            Serial.print("Inbox count after send: ");
            Serial.println(after);
            showValue(tft, AFTER_Y, "Checking: ", after, TftTouchShield.WHITE);
            if (after > before) {
                Serial.println("Delivery confirmed");
                return after;
            }
        }
        Serial.println("Gave up waiting for delivery");
        return after;
    }

    private static int pollMessageCount() {
        int count = -1;
        for (int attempt = 0; attempt < CONNECT_RETRY_ATTEMPTS; attempt++) {
            count = Pop3Client.messageCount(
                    MCU.getSecretStore().getString("smtp.host"), POP3_PORT,
                    MCU.getSecretStore().getString("smtp.username"), MCU.getSecretStore().getString("smtp.password"));
            if (count != -1) {
                return count;
            }
            Delay.seconds(CONNECT_RETRY_DELAY_SECONDS);
        }
        return count;
    }

    private static void connectWifi() {
        Serial.println("Starting WiFi");
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        while (WIFI.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(500);
        }
        Serial.println("WiFi connected");
    }

    private static void waitForTap(TftTouchShield tft) {
        while (!tft.readTouch()) {
            Delay.millis(TOUCH_POLL_MILLIS);
        }
        while (tft.readTouch()) {
            Delay.millis(TOUCH_POLL_MILLIS);
        }
    }

    private static void clearBody(TftTouchShield tft) {
        tft.fillRect(0, HEADER_HEIGHT, tft.width(),
                tft.height() - HEADER_HEIGHT, TftTouchShield.BLACK);
    }

    private static void showStatus(TftTouchShield tft, String text, int color) {
        tft.fillRect(0, STATUS_Y, tft.width(), 28, TftTouchShield.BLACK);
        tft.setTextSize(2);
        tft.setTextColor(color, TftTouchShield.BLACK);
        tft.setCursor(MARGIN, STATUS_Y);
        tft.print(text);
    }

    private static void showLine(TftTouchShield tft, int y, String text, int color) {
        tft.fillRect(0, y, tft.width(), 22, TftTouchShield.BLACK);
        tft.setTextSize(2);
        tft.setTextColor(color, TftTouchShield.BLACK);
        tft.setCursor(MARGIN, y);
        tft.print(text);
    }

    private static void showValue(TftTouchShield tft, int y, String label, int value, int color) {
        tft.fillRect(0, y, tft.width(), 22, TftTouchShield.BLACK);
        tft.setTextSize(2);
        tft.setTextColor(color, TftTouchShield.BLACK);
        tft.setCursor(MARGIN, y);
        tft.print(label);
        tft.print(value);
    }
}
