package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.BluetoothLe;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Bluetooth LE devices the Chain Captain hears, through {@link BluetoothLe#scan}: every few seconds it
 * listens to every advertisement, then shows the devices on the display, strongest signal first, one per line with
 * its advertised name (or, for a device that advertises none, the end of its address) and its RSSI in dBm, colored
 * green, yellow or red by strength. The full list, with each address, goes to USB serial too.
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainBleScan {
    private static final int SCAN_MILLIS = 4000;
    private static final int TEXT_SIZE = 2;
    private static final int ROW_HEIGHT = 16;
    private static final int FIRST_ROW_Y = 28;
    private static final int COLUMNS = 20;
    private static final int RSSI_COLUMNS = 4;
    private static final int NAME_COLUMNS = COLUMNS - RSSI_COLUMNS - 1;
    private static final int ADDRESS_TAIL = 8;
    private static final int STRONG_RSSI = -60;
    private static final int MEDIUM_RSSI = -80;
    private static final int GRAY = 0x8410;

    private static final byte[] ADDRESS = new byte[BluetoothLe.ADDRESS_LENGTH];
    private static final byte[] NAME = new byte[32];

    private ChainCaptainBleScan() {
    }

    /** Starts USB serial and the display, then scans and shows the devices around repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        BluetoothLe radio = MCU.getBluetoothLe();
        int rows = (display.height() - FIRST_ROW_Y) / ROW_HEIGHT;
        display.fillScreen(Display.BLACK);
        display.setTextSize(TEXT_SIZE);

        while (true) {
            header(display, "scanning...  ");
            int count = radio.scan(SCAN_MILLIS);
            if (count < 0) {
                header(display, "radio failed ");
                Serial.println("BLE scan: the radio did not start");
                Delay.millis(SCAN_MILLIS);
                continue;
            }
            header(display, "devices ");
            printNumber(display, count, 3);
            display.print("  ");
            report(radio, count);
            show(display, radio, count, rows);
        }
    }

    private static void header(Display display, String state) {
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("BLE ");
        display.print(state);
    }

    private static void show(Display display, BluetoothLe radio, int count, int rows) {
        int shown = Math.min(count, rows);
        for (int index = 0; index < shown; index++) {
            int rssi = radio.scannedRssi(index);
            int nameLength = radio.scannedName(index, NAME);
            display.setCursor(0, FIRST_ROW_Y + index * ROW_HEIGHT);
            if (nameLength > 0) {
                display.setTextColor(Display.WHITE, Display.BLACK);
                printPadded(display, NAME, 0, nameLength, NAME_COLUMNS);
            } else {
                int addressLength = radio.scannedAddress(index, ADDRESS);
                int start = Math.max(0, addressLength - ADDRESS_TAIL);
                display.setTextColor(GRAY, Display.BLACK);
                printPadded(display, ADDRESS, start, addressLength, NAME_COLUMNS);
            }
            display.print(' ');
            display.setTextColor(rssiColor(rssi), Display.BLACK);
            printNumber(display, rssi, RSSI_COLUMNS);
        }
        int cleared = FIRST_ROW_Y + shown * ROW_HEIGHT;
        display.fillRect(0, cleared, display.width(), display.height() - cleared, Display.BLACK);
    }

    private static void report(BluetoothLe radio, int count) {
        Serial.print("BLE scan devices=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            Serial.print("  ");
            writeBytes(ADDRESS, radio.scannedAddress(index, ADDRESS));
            Serial.print(" rssi=");
            Serial.print(radio.scannedRssi(index));
            Serial.print(" name=");
            int nameLength = radio.scannedName(index, NAME);
            if (nameLength == 0) {
                Serial.println("(none)");
            } else {
                writeBytes(NAME, nameLength);
                Serial.println("");
            }
        }
    }

    private static int rssiColor(int rssi) {
        return rssi >= STRONG_RSSI ? Display.GREEN : rssi >= MEDIUM_RSSI ? Display.YELLOW : Display.RED;
    }

    private static void writeBytes(byte[] bytes, int length) {
        for (int i = 0; i < length; i++) {
            Serial.write(bytes[i] & 0xFF);
        }
    }

    /** Prints {@code bytes[start..end)} as ASCII in exactly {@code columns} characters, cut or padded with spaces. */
    private static void printPadded(Display display, byte[] bytes, int start, int end, int columns) {
        for (int column = 0; column < columns; column++) {
            int index = start + column;
            int value = index < end ? bytes[index] & 0xFF : ' ';
            display.print(value >= ' ' && value < 0x7F ? (char) value : '?');
        }
    }

    /** Prints {@code value}, sign included, right-aligned in {@code columns} characters without allocating. */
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
