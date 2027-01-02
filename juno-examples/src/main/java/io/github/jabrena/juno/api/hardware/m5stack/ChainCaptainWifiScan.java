package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Wi-Fi networks the Chain Captain hears and shows any one of them in detail.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainWifiScan {
    private static final int TEXT_SIZE = 2;
    private static final int ROW_HEIGHT = 16;
    private static final int FIRST_ROW_Y = 24;
    private static final int FOOTER_Y = 230;
    private static final int COLUMNS = 20;
    private static final int RSSI_COLUMNS = 4;
    private static final int NAME_COLUMNS = COLUMNS - RSSI_COLUMNS - 1;
    private static final int STRONG_RSSI = -60;
    private static final int MEDIUM_RSSI = -80;
    private static final int GRAY = 0x8410;
    private static final int SELECTED = 0x001F;

    private static final int BUTTON_PREVIOUS = 0;
    private static final int BUTTON_OK = 1;
    private static final int BUTTON_NEXT = 2;

    private static final Wifi WIFI = MCU.getWifi();
    private static final byte[] NAME = new byte[32];

    private ChainCaptainWifiScan() {
    }

    /** Starts the scan, then follows the buttons between the list and detail views. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        Display display = MCU.getDisplay();
        Button[] buttons = MCU.getButtons();
        int rows = (FOOTER_Y - FIRST_ROW_Y) / ROW_HEIGHT;
        display.setTextSize(TEXT_SIZE);

        int count = scan(display);
        int selected = 0;
        int top = 0;
        boolean detail = false;
        showList(display, count, selected, top, rows);
        while (true) {
            int pressed = pressedButton(buttons);
            if (pressed == BUTTON_OK && count > 0) {
                detail = !detail;
                Serial.println(detail ? "button OK: detail" : "button OK: list");
                if (detail) {
                    showDetail(display, count, selected);
                } else {
                    showList(display, count, selected, top, rows);
                }
            } else if (pressed == BUTTON_PREVIOUS && count > 0) {
                selected = (selected + count - 1) % count;
                Serial.println("button PREV: previous");
                if (detail) {
                    showDetail(display, count, selected);
                } else {
                    top = Math.min(Math.max(top, selected - rows + 1), selected);
                    showList(display, count, selected, top, rows);
                }
            } else if (pressed == BUTTON_NEXT && count > 0) {
                selected = (selected + 1) % count;
                Serial.println("button NEXT: next");
                if (detail) {
                    showDetail(display, count, selected);
                } else {
                    top = Math.min(Math.max(top, selected - rows + 1), selected);
                    showList(display, count, selected, top, rows);
                }
            }
            Delay.millis(10);
        }
    }

    private static int pressedButton(Button[] buttons) {
        if (buttons[BUTTON_PREVIOUS].wasPressed()) {
            return BUTTON_PREVIOUS;
        }
        if (buttons[BUTTON_OK].wasPressed()) {
            return BUTTON_OK;
        }
        if (buttons[BUTTON_NEXT].wasPressed()) {
            return BUTTON_NEXT;
        }
        return -1;
    }

    private static int scan(Display display) {
        display.fillScreen(Display.BLACK);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Wi-Fi scanning...");
        int count = WIFI.scanNetworks();
        if (count < 0) {
            Serial.println("Wi-Fi scan: the radio did not start");
            return 0;
        }
        report(count);
        return count;
    }

    private static void showList(Display display, int count, int selected, int top, int rows) {
        display.fillScreen(Display.BLACK);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Wi-Fi ");
        printNumber(display, count == 0 ? 0 : selected + 1, 3);
        display.print('/');
        printNumber(display, count, 3);
        int shown = Math.min(count - top, rows);
        for (int row = 0; row < shown; row++) {
            int index = top + row;
            int background = index == selected ? SELECTED : Display.BLACK;
            display.setCursor(0, FIRST_ROW_Y + row * ROW_HEIGHT);
            int nameLength = WIFI.scannedSsid(index, NAME);
            display.setTextColor(nameLength == 0 ? GRAY : Display.WHITE, background);
            if (nameLength == 0) {
                printPadded(display, "(hidden)", NAME_COLUMNS);
            } else {
                printPadded(display, NAME, nameLength, NAME_COLUMNS);
            }
            display.print(' ');
            display.setTextColor(rssiColor(WIFI.scannedRssi(index)), background);
            printNumber(display, WIFI.scannedRssi(index), RSSI_COLUMNS);
        }
        int cleared = FIRST_ROW_Y + Math.max(shown, 0) * ROW_HEIGHT;
        display.fillRect(0, cleared, display.width(), FOOTER_Y - cleared, Display.BLACK);
        if (count == 0) {
            display.setCursor(0, FIRST_ROW_Y);
            display.setTextColor(Display.WHITE, Display.BLACK);
            display.print("no networks heard");
        }
        footer(display, "PREV up  OK open  NEXT down");
    }

    private static void showDetail(Display display, int count, int index) {
        display.fillScreen(Display.BLACK);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Network ");
        printNumber(display, index + 1, 2);
        display.print(" of ");
        printNumber(display, count, 2);

        int nameLength = WIFI.scannedSsid(index, NAME);
        int rssi = WIFI.scannedRssi(index);
        int channel = WIFI.scannedChannel(index);
        int band = WIFI.scannedBand(index);
        int security = WIFI.scannedSecurity(index);
        int y = FIRST_ROW_Y;
        display.setTextColor(Display.WHITE, Display.BLACK);
        if (nameLength == 0) {
            y = line(display, y);
            display.setTextColor(GRAY, Display.BLACK);
            display.print("(hidden)");
        } else {
            for (int start = 0; start < nameLength; start += COLUMNS) {
                y = line(display, y);
                printPadded(display, NAME, start, Math.min(nameLength, start + COLUMNS), COLUMNS);
            }
        }
        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("RSSI ");
        display.setTextColor(rssiColor(rssi), Display.BLACK);
        printNumber(display, rssi, 1);
        display.print(" dBm");
        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("Channel ");
        display.setTextColor(Display.WHITE, Display.BLACK);
        printNumber(display, channel, 2);
        display.print(band == Wifi.BAND_5_GHZ ? " 5GHz" : " 2.4GHz");
        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("Security ");
        display.setTextColor(Display.WHITE, Display.BLACK);
        printSecurity(display, security);
        display.setTextColor(Display.YELLOW, Display.BLACK);
        line(display, y);
        display.print("Joinable ");
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.print(WIFI.scannedJoinable(index) ? "yes" : "no");
        footer(display, "PREV prev  OK back  NEXT next");
        reportNetwork(index);
    }

    private static void report(int count) {
        Serial.print("Wi-Fi scan networks=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            reportNetwork(index);
        }
    }

    private static void reportNetwork(int index) {
        int nameLength = WIFI.scannedSsid(index, NAME);
        Serial.print("  #");
        Serial.print(index + 1);
        Serial.print(' ');
        if (nameLength == 0) {
            Serial.print("(hidden)");
        } else {
            for (int character = 0; character < nameLength; character++) {
                Serial.write(NAME[character] & 0xFF);
            }
        }
        Serial.print(" rssi=");
        Serial.print(WIFI.scannedRssi(index));
        Serial.print(" channel=");
        Serial.print(WIFI.scannedChannel(index));
        Serial.println(WIFI.scannedBand(index) == Wifi.BAND_5_GHZ ? " band=5GHz" : " band=2.4GHz");
    }

    private static int line(Display display, int y) {
        display.setCursor(0, y);
        return y + ROW_HEIGHT;
    }

    private static void footer(Display display, String hint) {
        display.setTextSize(1);
        display.setCursor(0, FOOTER_Y);
        display.setTextColor(GRAY, Display.BLACK);
        display.print(hint);
        display.setTextSize(TEXT_SIZE);
    }

    private static void printSecurity(Display display, int security) {
        display.print(security == Wifi.SECURITY_OPEN ? "open" : security == Wifi.SECURITY_PERSONAL ? "personal"
                : security == Wifi.SECURITY_ENTERPRISE ? "enterprise" : "unknown");
    }

    private static int rssiColor(int rssi) {
        return rssi >= STRONG_RSSI ? Display.GREEN : rssi >= MEDIUM_RSSI ? Display.YELLOW : Display.RED;
    }

    private static void printPadded(Display display, String value, int columns) {
        int length = Math.min(value.length(), columns);
        for (int index = 0; index < length; index++) {
            display.print(value.charAt(index));
        }
        for (int index = length; index < columns; index++) {
            display.print(' ');
        }
    }

    private static void printPadded(Display display, byte[] bytes, int length, int columns) {
        int shown = Math.min(length, columns);
        for (int index = 0; index < shown; index++) {
            int value = bytes[index] & 0xFF;
            display.print(value >= ' ' && value < 0x7F ? (char) value : '?');
        }
        for (int index = shown; index < columns; index++) {
            display.print(' ');
        }
    }

    private static void printPadded(Display display, byte[] bytes, int start, int end, int columns) {
        for (int column = 0; column < columns; column++) {
            int index = start + column;
            int value = index < end ? bytes[index] & 0xFF : ' ';
            display.print(value >= ' ' && value < 0x7F ? (char) value : '?');
        }
    }

    private static void printNumber(Display display, int value, int columns) {
        int magnitude = Math.abs(value);
        int digits = 1;
        for (int rest = magnitude / 10; rest > 0; rest /= 10) {
            digits++;
        }
        int width = digits + (value < 0 ? 1 : 0);
        for (int pad = width; pad < columns; pad++) {
            display.print(' ');
        }
        if (value < 0) {
            display.print('-');
        }
        int divisor = 1;
        for (int digit = 1; digit < digits; digit++) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + magnitude / divisor % 10));
        }
    }
}
