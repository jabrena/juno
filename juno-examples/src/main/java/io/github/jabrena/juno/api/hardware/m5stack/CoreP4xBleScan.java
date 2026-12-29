package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.BluetoothLe;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Bluetooth LE devices the CoreP4X hears through its Stamp-AddOn C6, strongest signal first. Each row shows
 * the advertised name, or the company identifier and address of a device without one, and its signal strength. Touch a
 * row to see that device's address and manufacturer data at the bottom, and the bar at the top to scan again. Every
 * scan is also reported on USB serial. Classic Bluetooth devices do not appear: the C6 only has Bluetooth LE.
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xBleScan {
    private static final int SCAN_MILLIS = 4000;
    private static final int BAR_HEIGHT = 48;
    private static final int ROW_HEIGHT = 24;
    private static final int ROWS = 15;
    private static final int PANEL_Y = BAR_HEIGHT + ROWS * ROW_HEIGHT;
    private static final int PANEL_LINE = 24;
    private static final int LABEL_COLUMNS = 34;
    private static final int RSSI_COLUMNS = 5;
    private static final int DATA_BYTES_PER_LINE = 19;
    private static final int STRONG_RSSI = -60;
    private static final int MEDIUM_RSSI = -80;

    private static final byte[] ADDRESS = new byte[BluetoothLe.ADDRESS_LENGTH];
    private static final byte[] NAME = new byte[32];
    private static final byte[] DATA = new byte[BluetoothLe.MANUFACTURER_DATA_CAPACITY];

    private CoreP4xBleScan() {
    }

    /** Scans once, then follows the touch screen. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        Display display = MCU.getDisplay();
        MultiTouchScreen touch = MCU.getTouchScreen();
        BluetoothLe radio = new StampAddOnC6().getBluetoothLe();
        display.setTextSize(2);

        int count = scan(display, radio);
        boolean wasPressed = false;
        while (true) {
            boolean pressed = touch.readTouch();
            if (pressed && !wasPressed) {
                int y = touch.touchY();
                int row = (y - BAR_HEIGHT) / ROW_HEIGHT;
                if (y < BAR_HEIGHT) {
                    count = scan(display, radio);
                } else if (row < Math.min(count, ROWS)) {
                    showDevice(display, radio, row);
                }
            }
            wasPressed = pressed;
            Delay.millis(10);
        }
    }

    /** Scans, shows and reports the devices heard; returns their number, or -1 when the add-on does not answer. */
    private static int scan(Display display, BluetoothLe radio) {
        display.fillScreen(Display.BLACK);
        bar(display, "Scanning...");
        int count = radio.scan(SCAN_MILLIS);
        if (count < 0) {
            bar(display, "No Stamp-AddOn C6. Touch: retry");
            Serial.println("Stamp-AddOn C6: no answer");
            return count;
        }
        bar(display, "Touch here to scan again");
        Serial.print("BLE scan devices=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            if (index < ROWS) {
                showRow(display, radio, index);
            }
            report(radio, index);
        }
        return count;
    }

    private static void bar(Display display, String text) {
        display.fillRect(0, 0, display.width(), BAR_HEIGHT, Display.BLUE);
        display.setCursor(12, 16);
        display.setTextColor(Display.WHITE, Display.BLUE);
        display.print(text);
    }

    private static void showRow(Display display, BluetoothLe radio, int index) {
        display.setCursor(0, BAR_HEIGHT + index * ROW_HEIGHT + 4);
        int printed = radio.scannedName(index, NAME);
        if (printed > 0) {
            display.setTextColor(Display.WHITE, Display.BLACK);
            printText(display, NAME, printed);
        } else {
            display.setTextColor(Display.CYAN, Display.BLACK);
            printCompany(display, radio.scannedManufacturerData(index, DATA));
            display.print(' ');
            int length = radio.scannedAddress(index, ADDRESS);
            printText(display, ADDRESS, length);
            printed = 5 + length;
        }
        for (; printed < LABEL_COLUMNS; printed++) {
            display.print(' ');
        }
        int rssi = radio.scannedRssi(index);
        display.setTextColor(rssi >= STRONG_RSSI ? Display.GREEN : rssi >= MEDIUM_RSSI ? Display.YELLOW : Display.RED,
                Display.BLACK);
        printRssi(display, rssi);
    }

    private static void showDevice(Display display, BluetoothLe radio, int index) {
        display.fillRect(0, PANEL_Y, display.width(), display.height() - PANEL_Y, Display.BLACK);
        display.setTextColor(Display.YELLOW, Display.BLACK);
        display.setCursor(0, PANEL_Y);
        printText(display, ADDRESS, radio.scannedAddress(index, ADDRESS));
        int length = radio.scannedManufacturerData(index, DATA);
        display.print(length == 0 ? "  no maker data" : "  maker data:");
        for (int i = 0; i < length; i++) {
            if (i % DATA_BYTES_PER_LINE == 0) {
                display.setCursor(0, PANEL_Y + PANEL_LINE * (1 + i / DATA_BYTES_PER_LINE));
            }
            printHex(display, DATA[i]);
        }
        Serial.print("selected ");
        report(radio, index);
    }

    private static void report(BluetoothLe radio, int index) {
        Serial.print("  #");
        Serial.print(index + 1);
        Serial.print(' ');
        write(ADDRESS, radio.scannedAddress(index, ADDRESS));
        Serial.print(" rssi=");
        Serial.print(radio.scannedRssi(index));
        Serial.print(" name=");
        write(NAME, radio.scannedName(index, NAME));
        Serial.println("");
    }

    private static void write(byte[] bytes, int length) {
        for (int i = 0; i < length; i++) {
            Serial.write(bytes[i] & 0xFF);
        }
    }

    /** The company identifier that starts the manufacturer data, as four hex digits, or dashes without one. */
    private static void printCompany(Display display, int dataLength) {
        if (dataLength < 2) {
            display.print("----");
            return;
        }
        printHex(display, DATA[1]);
        printHex(display, DATA[0]);
    }

    private static void printHex(Display display, int value) {
        display.print(hexDigit(value >> 4 & 0x0F));
        display.print(hexDigit(value & 0x0F));
    }

    private static char hexDigit(int value) {
        return (char) (value < 10 ? '0' + value : 'a' + value - 10);
    }

    private static void printText(Display display, byte[] bytes, int length) {
        for (int i = 0; i < length; i++) {
            int value = bytes[i] & 0xFF;
            display.print(value >= ' ' && value < 0x7F ? (char) value : '?');
        }
    }

    /** An RSSI, from 0 to -127, right-aligned without allocating. */
    private static void printRssi(Display display, int rssi) {
        int magnitude = Math.abs(rssi);
        int digits = magnitude >= 100 ? 3 : magnitude >= 10 ? 2 : 1;
        for (int pad = digits + 1; pad < RSSI_COLUMNS; pad++) {
            display.print(' ');
        }
        display.print(rssi < 0 ? '-' : ' ');
        for (int divisor = digits == 3 ? 100 : digits == 2 ? 10 : 1; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + magnitude / divisor % 10));
        }
    }
}
