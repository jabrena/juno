package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Joins Wi-Fi through the CoreP4X's Stamp-AddOn C6 and shows on the display whether the add-on answers, the state of the
 * connection and the board's address. The network's name and password come from {@code wifi.ssid} and
 * {@code wifi.password} in the board's secret store; the password is never shown. Each change is also printed over
 * serial.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xWifiStatus {
    private static final int COLUMNS = 26;
    private static final int GLYPH_WIDTH = 6;
    private static final int LINE_HEIGHT = 12;
    private static final int JOINING = -1;

    private static final Display DISPLAY = MCU.getDisplay();
    private static final int SCALE = Math.max(1, DISPLAY.width() / (COLUMNS * GLYPH_WIDTH));
    private static final int[] ADDRESS = new int[4];

    private CoreP4xWifiStatus() {
    }

    /** Starts the add-on, joins the network, then redraws a line whenever it changes. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        DISPLAY.fillScreen(Display.BLACK);
        DISPLAY.setTextSize(SCALE);
        show(0, "Wi-Fi through the C6", Display.CYAN);

        StampAddOnC6 addOn = new StampAddOnC6();
        show(2, "Add-on: starting", Display.YELLOW);
        while (!addOn.begin()) {
            show(2, "Add-on: no answer", Display.RED);
            Delay.millis(5000);
        }
        show(2, "Add-on: ready", Display.GREEN);

        SecretStore secrets = MCU.getSecretStore();
        String ssid = secrets.getString("wifi.ssid");
        String password = secrets.getString("wifi.password");
        if (ssid == null || password == null) {
            show(3, "Wi-Fi: no credentials", Display.RED);
            return;
        }
        Wifi wifi = addOn.getWifi();
        show(3, "Wi-Fi: joining", Display.YELLOW);
        wifi.begin(ssid, password);
        follow(wifi);
    }

    private static void follow(Wifi wifi) {
        int shown = JOINING;
        while (true) {
            int status = visible(wifi.status());
            if (status != shown) {
                shown = status;
                showStatus(wifi, status);
            }
            Delay.millis(500);
        }
    }

    /** The radio passes through several states while it joins; the display shows them as one. */
    private static int visible(int status) {
        return switch (status) {
            case Wifi.STATUS_CONNECTED, Wifi.STATUS_SSID_NOT_FOUND, Wifi.STATUS_NO_SHIELD -> status;
            default -> JOINING;
        };
    }

    private static void showStatus(Wifi wifi, int status) {
        if (status == Wifi.STATUS_CONNECTED) {
            show(3, "Wi-Fi: connected", Display.GREEN);
            showAddress(wifi);
            return;
        }
        if (status == Wifi.STATUS_SSID_NOT_FOUND) {
            show(3, "Wi-Fi: network not found", Display.RED);
        } else if (status == Wifi.STATUS_NO_SHIELD) {
            show(3, "Wi-Fi: no answer", Display.RED);
        } else {
            show(3, "Wi-Fi: joining", Display.YELLOW);
        }
        clear(4);
    }

    private static void showAddress(Wifi wifi) {
        wifi.localIP(ADDRESS);
        startLine(4, Display.WHITE);
        DISPLAY.print("Address: ");
        for (int part = 0; part < ADDRESS.length; part++) {
            if (part > 0) {
                DISPLAY.print('.');
            }
            printOctet(ADDRESS[part]);
        }
    }

    private static void printOctet(int value) {
        if (value >= 100) {
            DISPLAY.print((char) ('0' + value / 100));
        }
        if (value >= 10) {
            DISPLAY.print((char) ('0' + value / 10 % 10));
        }
        DISPLAY.print((char) ('0' + value % 10));
    }

    private static void show(int line, String text, int color) {
        startLine(line, color);
        DISPLAY.print(text);
        Serial.println(text);
    }

    private static void startLine(int line, int color) {
        clear(line);
        DISPLAY.setCursor(SCALE * GLYPH_WIDTH / 2, top(line));
        DISPLAY.setTextColor(color, Display.BLACK);
    }

    private static void clear(int line) {
        DISPLAY.fillRect(0, top(line), DISPLAY.width(), SCALE * LINE_HEIGHT, Display.BLACK);
    }

    private static int top(int line) {
        return SCALE * (GLYPH_WIDTH + line * LINE_HEIGHT);
    }
}
