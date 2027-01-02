package io.github.jabrena.juno.api.hardware.net.email;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.lcd.LcdKeypadShield;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.email.Pop3Client;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Connects to WiFi and the mailbox configured by the {@code smtp.host}, {@code smtp.username}, and {@code smtp.password}
 * entries in the board's secret store (the same account {@link Smtp} would send from — POP3S on {@link #POP3_PORT}
 * needs no separate credentials), polls {@link Pop3Client#messageCount} every {@link
 * #POLL_INTERVAL_SECONDS} seconds, and shows the current message count on the LCD Keypad Shield's first
 * row ({@code "Inbox: N"}), or {@code "Inbox: err N"} for a negative result — see {@link
 * Pop3Client#messageCount}'s Javadoc for what each error code means. Every poll is also logged to
 * Serial.
 *
 * @since 0.1.0
 */
@Board(ArduinoUnoR4WiFiBoard.class)
public final class InboxCount {
    private static final Wifi WIFI = MCU.getWifi();

    private final LcdKeypadShield lcd = new LcdKeypadShield();
    private static final int POP3_PORT = 995;
    private static final int POLL_INTERVAL_SECONDS = 30;
    // Wifi#status can report STATUS_CONNECTED slightly before the module's TCP/IP stack (DHCP
    // lease, routing) is actually ready to accept an outbound connection, so a connection attempt
    // right after connecting can fail with -1 even though every later one succeeds. Retrying a
    // few times, a couple of seconds apart, absorbs that one-off race instead of surfacing it.
    private static final int CONNECT_RETRY_ATTEMPTS = 5;
    private static final int CONNECT_RETRY_DELAY_SECONDS = 2;

    public static void main(String[] args) {
        new InboxCount().run();
    }

    private void run() {
        Serial.begin(BaudRate.BAUD_115200);

        lcd.print("Connecting...");

        connectWifi();

        lcd.clear();
        lcd.print("Inbox: ?");

        while (true) {
            showCount(pollMessageCount());
            Delay.seconds(POLL_INTERVAL_SECONDS);
        }
    }

    private int pollMessageCount() {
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

    private void showCount(int count) {
        lcd.setCursor(0, 0);
        if (count >= 0) {
            lcd.print("Inbox: ");
            lcd.print(count);
            lcd.print("     ");
            Serial.print("Inbox count: ");
            Serial.println(count);
        } else {
            lcd.print("Inbox: err ");
            lcd.print(count);
            Serial.print("Inbox count failed: ");
            Serial.println(count);
        }
    }

    private void connectWifi() {
        Serial.println("Starting WiFi");
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        while (WIFI.status() != Wifi.STATUS_CONNECTED) {
            Delay.millis(500);
        }
        Serial.println("WiFi connected");
    }
}
