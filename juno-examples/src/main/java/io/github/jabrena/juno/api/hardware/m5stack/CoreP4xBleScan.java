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
 * Lists the Bluetooth LE devices the CoreP4X hears through its Stamp-AddOn C6, strongest signal first, six to a page.
 * Each row shows the advertised name, or the company identifier and the end of the address of a device without one, and
 * its signal strength. Touch a row to highlight it and see its full address and manufacturer data at the bottom; the
 * two buttons at the top scan again and show the next page. Every scan and every touched row is also reported on USB
 * serial. Classic Bluetooth devices do not appear: the C6 only has Bluetooth LE.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xBleScan {
    private static final int SCAN_MILLIS = 4000;
    private static final int LARGE_TEXT = 3;
    private static final int LARGE_TEXT_HEIGHT = 24;
    private static final int SMALL_TEXT = 2;
    private static final int BAR_HEIGHT = 64;
    private static final int ROW_HEIGHT = 54;
    private static final int ROWS = 6;
    private static final int PANEL_Y = BAR_HEIGHT + ROWS * ROW_HEIGHT;
    private static final int LABEL_COLUMNS = 21;
    private static final int RSSI_COLUMNS = 5;
    private static final int ADDRESS_START = 3;
    private static final int DATA_BYTES_PER_LINE = 19;
    private static final int STRONG_RSSI = -60;
    private static final int MEDIUM_RSSI = -80;
    private static final int HIGHLIGHT = 0x4208;
    private static final int NONE = -1;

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

        int count = scan(display, radio);
        int first = 0;
        int selected = NONE;
        boolean wasPressed = false;
        while (true) {
            boolean pressed = touch.readTouch();
            if (pressed && !wasPressed) {
                int y = touch.touchY();
                int index = first + (y - BAR_HEIGHT) / ROW_HEIGHT;
                if (y >= BAR_HEIGHT) {
                    if (y < PANEL_Y && index < count) {
                        if (selected != NONE) {
                            showRow(display, radio, selected, false);
                        }
                        selected = index;
                        showRow(display, radio, selected, true);
                        showDevice(display, radio, selected);
                    }
                } else if (touch.touchX() < display.width() / 2) {
                    count = scan(display, radio);
                    first = 0;
                    selected = NONE;
                } else if (count > ROWS) {
                    first = first + ROWS < count ? first + ROWS : 0;
                    selected = NONE;
                    showPage(display, radio, first, count);
                }
            }
            wasPressed = pressed;
            Delay.millis(10);
        }
    }

    /** Scans, shows and reports the devices heard; returns their number, or -1 when the add-on does not answer. */
    private static int scan(Display display, BluetoothLe radio) {
        display.fillScreen(Display.BLACK);
        message(display, "Scanning...");
        int count = radio.scan(SCAN_MILLIS);
        if (count < 0) {
            button(display, 0, "Scan");
            message(display, "No Stamp-AddOn C6");
            Serial.println("Stamp-AddOn C6: no answer");
            return count;
        }
        Serial.print("BLE scan devices=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            report(radio, index);
        }
        showPage(display, radio, 0, count);
        return count;
    }

    private static void showPage(Display display, BluetoothLe radio, int first, int count) {
        display.fillScreen(Display.BLACK);
        button(display, 0, "Scan");
        if (count > ROWS) {
            button(display, display.width() / 2, "Next page");
        } else if (count == 0) {
            message(display, "No devices");
        }
        for (int index = first; index < Math.min(count, first + ROWS); index++) {
            showRow(display, radio, index, false);
        }
    }

    private static void button(Display display, int x, String text) {
        display.fillRect(x + 2, 2, display.width() / 2 - 4, BAR_HEIGHT - 4, Display.BLUE);
        display.setTextSize(LARGE_TEXT);
        display.setCursor(x + 24, (BAR_HEIGHT - LARGE_TEXT_HEIGHT) / 2);
        display.setTextColor(Display.WHITE, Display.BLUE);
        display.print(text);
    }

    private static void message(Display display, String text) {
        display.fillRect(0, BAR_HEIGHT, display.width(), ROW_HEIGHT, Display.BLACK);
        display.setTextSize(LARGE_TEXT);
        display.setCursor(24, BAR_HEIGHT + (ROW_HEIGHT - LARGE_TEXT_HEIGHT) / 2);
        display.setTextColor(Display.YELLOW, Display.BLACK);
        display.print(text);
    }

    private static void showRow(Display display, BluetoothLe radio, int index, boolean highlighted) {
        int y = BAR_HEIGHT + index % ROWS * ROW_HEIGHT;
        int background = highlighted ? HIGHLIGHT : Display.BLACK;
        display.fillRect(0, y, display.width(), ROW_HEIGHT - 2, background);
        display.setTextSize(LARGE_TEXT);
        display.setCursor(4, y + (ROW_HEIGHT - LARGE_TEXT_HEIGHT) / 2);
        int printed = Math.min(radio.scannedName(index, NAME), LABEL_COLUMNS);
        if (printed > 0) {
            display.setTextColor(Display.WHITE, background);
            printText(display, NAME, 0, printed);
        } else {
            display.setTextColor(Display.CYAN, background);
            printCompany(display, radio.scannedManufacturerData(index, DATA));
            display.print(' ');
            int length = radio.scannedAddress(index, ADDRESS);
            printText(display, ADDRESS, ADDRESS_START, length);
            printed = 5 + length - ADDRESS_START;
        }
        for (; printed < LABEL_COLUMNS; printed++) {
            display.print(' ');
        }
        int rssi = radio.scannedRssi(index);
        display.setTextColor(rssi >= STRONG_RSSI ? Display.GREEN : rssi >= MEDIUM_RSSI ? Display.YELLOW : Display.RED,
                background);
        printRssi(display, rssi);
    }

    private static void showDevice(Display display, BluetoothLe radio, int index) {
        display.fillRect(0, PANEL_Y, display.width(), display.height() - PANEL_Y, Display.BLACK);
        display.setTextColor(Display.YELLOW, Display.BLACK);
        display.setTextSize(LARGE_TEXT);
        display.setCursor(4, PANEL_Y + 4);
        printText(display, ADDRESS, 0, radio.scannedAddress(index, ADDRESS));
        display.setTextSize(SMALL_TEXT);
        int length = radio.scannedManufacturerData(index, DATA);
        for (int i = 0; i < length; i++) {
            if (i % DATA_BYTES_PER_LINE == 0) {
                display.setCursor(4, PANEL_Y + 40 + 24 * (i / DATA_BYTES_PER_LINE));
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

    private static void printText(Display display, byte[] bytes, int start, int end) {
        for (int i = start; i < end; i++) {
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
