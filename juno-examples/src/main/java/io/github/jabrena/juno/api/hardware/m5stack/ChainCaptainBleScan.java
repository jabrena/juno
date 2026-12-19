package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.BluetoothLe;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Bluetooth LE devices the Chain Captain hears, through {@link BluetoothLe#scan}, and shows any one of them
 * in detail. The list view shows every device, strongest signal first, one per line with its advertised name (or, for
 * a device that advertises none, its company and the end of its address) and its RSSI colored by strength; it scrolls,
 * so every device can be reached. PREV and NEXT move the selection, OK opens the detail view, and the power key scans
 * again. The detail view shows the device's name, full address, RSSI, company and every byte of its manufacturer data;
 * PREV and NEXT step to the previous and next device, and OK goes back to the list. Each scan, and each device opened, is
 * also reported on USB serial.
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainBleScan {
    private static final int SCAN_MILLIS = 4000;
    private static final int TEXT_SIZE = 2;
    private static final int ROW_HEIGHT = 16;
    private static final int FIRST_ROW_Y = 24;
    private static final int FOOTER_Y = 230;
    private static final int COLUMNS = 20;
    private static final int RSSI_COLUMNS = 4;
    private static final int NAME_COLUMNS = COLUMNS - RSSI_COLUMNS - 1;
    private static final int COMPANY_COLUMNS = 6;
    private static final int ADDRESS_TAIL = NAME_COLUMNS - COMPANY_COLUMNS - 1;
    private static final int BYTES_PER_LINE = 6;
    private static final int STRONG_RSSI = -60;
    private static final int MEDIUM_RSSI = -80;
    private static final int GRAY = 0x8410;
    private static final int SELECTED = 0x001F;

    private static final int BUTTON_PREVIOUS = 0;
    private static final int BUTTON_OK = 1;
    private static final int BUTTON_NEXT = 2;
    private static final int POWER_BUTTON = 3;

    /** Bluetooth SIG company identifiers often heard around, and a short label for each. */
    private static final int[] COMPANY_IDS = {0x004C, 0x0006, 0x0075, 0x00E0, 0x012D, 0x009E, 0x038F, 0x0397};
    private static final String[] COMPANY_NAMES = {"Apple", "Microsoft", "Samsung", "Google", "Sony", "Bose", "Xiaomi",
        "LEGO"};

    private static final byte[] ADDRESS = new byte[BluetoothLe.ADDRESS_LENGTH];
    private static final byte[] NAME = new byte[32];
    private static final byte[] DATA = new byte[BluetoothLe.MANUFACTURER_DATA_CAPACITY];

    private ChainCaptainBleScan() {
    }

    /** Starts USB serial and the display, scans, then follows the buttons between the list and detail views. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        BluetoothLe radio = MCU.getBluetoothLe();
        Button[] buttons = MCU.getButtons();
        int rows = (FOOTER_Y - FIRST_ROW_Y) / ROW_HEIGHT;
        display.setTextSize(TEXT_SIZE);

        int count = scan(display, radio);
        int selected = 0;
        int top = 0;
        boolean detail = false;
        showList(display, radio, count, selected, top, rows);
        while (true) {
            boolean rescan = buttons[POWER_BUTTON].wasPressed();
            int pressed = pressedButton(buttons);
            if (rescan) {
                count = scan(display, radio);
                selected = 0;
                top = 0;
                detail = false;
                showList(display, radio, count, selected, top, rows);
            } else if (pressed == BUTTON_OK && count > 0) {
                detail = !detail;
                Serial.println(detail ? "button OK: detail" : "button OK: list");
                if (detail) {
                    showDetail(display, radio, count, selected);
                } else {
                    showList(display, radio, count, selected, top, rows);
                }
            } else if (pressed == BUTTON_PREVIOUS && count > 0) {
                selected = (selected + count - 1) % count;
                Serial.println("button PREV: previous");
                if (detail) {
                    showDetail(display, radio, count, selected);
                } else {
                    top = Math.min(Math.max(top, selected - rows + 1), selected);
                    showList(display, radio, count, selected, top, rows);
                }
            } else if (pressed == BUTTON_NEXT && count > 0) {
                selected = (selected + 1) % count;
                Serial.println("button NEXT: next");
                if (detail) {
                    showDetail(display, radio, count, selected);
                } else {
                    top = Math.min(Math.max(top, selected - rows + 1), selected);
                    showList(display, radio, count, selected, top, rows);
                }
            }
            Delay.millis(10);
        }
    }

    /** Returns exactly one user-button index, preserving the board mapping 0=PREV, 1=OK, 2=NEXT. */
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

    private static int scan(Display display, BluetoothLe radio) {
        display.fillScreen(Display.BLACK);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("BLE scanning...");
        int count = radio.scan(SCAN_MILLIS);
        if (count < 0) {
            Serial.println("BLE scan: the radio did not start");
            return 0;
        }
        report(radio, count);
        display.fillScreen(Display.BLACK);
        return count;
    }

    private static void showList(Display display, BluetoothLe radio, int count, int selected, int top, int rows) {
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("BLE devices ");
        printNumber(display, count == 0 ? 0 : selected + 1, 3);
        display.print('/');
        printNumber(display, count, 3);
        display.print(' ');
        int shown = Math.min(count - top, rows);
        for (int row = 0; row < shown; row++) {
            int index = top + row;
            int background = index == selected ? SELECTED : Display.BLACK;
            display.setCursor(0, FIRST_ROW_Y + row * ROW_HEIGHT);
            int nameLength = radio.scannedName(index, NAME);
            if (nameLength > 0) {
                display.setTextColor(Display.WHITE, background);
                printPadded(display, NAME, 0, nameLength, NAME_COLUMNS);
            } else {
                display.setTextColor(GRAY, background);
                printCompanyLabel(display, radio.scannedManufacturerData(index, DATA));
                display.print(' ');
                int addressLength = radio.scannedAddress(index, ADDRESS);
                printPadded(display, ADDRESS, Math.max(0, addressLength - ADDRESS_TAIL), addressLength, ADDRESS_TAIL);
            }
            display.print(' ');
            int rssi = radio.scannedRssi(index);
            display.setTextColor(rssiColor(rssi), background);
            printNumber(display, rssi, RSSI_COLUMNS);
        }
        int cleared = FIRST_ROW_Y + Math.max(shown, 0) * ROW_HEIGHT;
        display.fillRect(0, cleared, display.width(), FOOTER_Y - cleared, Display.BLACK);
        if (count == 0) {
            display.setCursor(0, FIRST_ROW_Y);
            display.setTextColor(Display.WHITE, Display.BLACK);
            display.print("no devices heard");
        }
        footer(display, "PREV up  OK open  NEXT down  PWR scan again");
    }

    private static void showDetail(Display display, BluetoothLe radio, int count, int index) {
        display.fillScreen(Display.BLACK);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Device ");
        printNumber(display, index + 1, 2);
        display.print(" of ");
        printNumber(display, count, 2);

        int nameLength = radio.scannedName(index, NAME);
        int addressLength = radio.scannedAddress(index, ADDRESS);
        int rssi = radio.scannedRssi(index);
        int dataLength = radio.scannedManufacturerData(index, DATA);

        int y = FIRST_ROW_Y;
        display.setTextColor(Display.WHITE, Display.BLACK);
        if (nameLength == 0) {
            y = line(display, y);
            display.setTextColor(GRAY, Display.BLACK);
            display.print("(no name)");
        } else {
            for (int start = 0; start < nameLength; start += COLUMNS) {
                y = line(display, y);
                printPadded(display, NAME, start, Math.min(nameLength, start + COLUMNS), COLUMNS);
            }
        }
        display.setTextColor(Display.WHITE, Display.BLACK);
        y = line(display, y);
        printPadded(display, ADDRESS, 0, addressLength, addressLength);

        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("RSSI ");
        display.setTextColor(rssiColor(rssi), Display.BLACK);
        printNumber(display, rssi, 1);
        display.print(" dBm");

        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("Company ");
        display.setTextColor(Display.WHITE, Display.BLACK);
        printCompany(display, dataLength);

        display.setTextColor(Display.YELLOW, Display.BLACK);
        y = line(display, y);
        display.print("Data ");
        printNumber(display, dataLength, 1);
        display.print(" bytes");
        display.setTextColor(Display.WHITE, Display.BLACK);
        for (int start = 0; start < dataLength && y + ROW_HEIGHT <= FOOTER_Y; start += BYTES_PER_LINE) {
            y = line(display, y);
            for (int i = start; i < Math.min(dataLength, start + BYTES_PER_LINE); i++) {
                printHexByte(display, DATA[i] & 0xFF);
                display.print(' ');
            }
        }
        footer(display, "A prev  B back  C next  PWR scan");
        reportDevice(radio, index);
    }

    /** Puts the cursor at line {@code y} and returns the y of the line after it. */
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

    private static void report(BluetoothLe radio, int count) {
        Serial.print("BLE scan devices=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            reportDevice(radio, index);
        }
    }

    private static void reportDevice(BluetoothLe radio, int index) {
        Serial.print("  #");
        Serial.print(index + 1);
        Serial.print(' ');
        writeBytes(ADDRESS, radio.scannedAddress(index, ADDRESS));
        Serial.print(" rssi=");
        Serial.print(radio.scannedRssi(index));
        Serial.print(" name=");
        int nameLength = radio.scannedName(index, NAME);
        if (nameLength == 0) {
            Serial.print("(none)");
        } else {
            writeBytes(NAME, nameLength);
        }
        int dataLength = radio.scannedManufacturerData(index, DATA);
        Serial.print(" data=");
        for (int i = 0; i < dataLength; i++) {
            int value = DATA[i] & 0xFF;
            Serial.write(hexDigit(value >> 4));
            Serial.write(hexDigit(value & 0x0F));
        }
        Serial.println("");
    }

    /** The company identifier at the start of manufacturer data, little-endian, or -1 when there is none. */
    private static int companyId(int dataLength) {
        return dataLength < 2 ? -1 : (DATA[0] & 0xFF) | (DATA[1] & 0xFF) << 8;
    }

    private static int companyIndex(int id) {
        for (int i = 0; i < COMPANY_IDS.length; i++) {
            if (COMPANY_IDS[i] == id) {
                return i;
            }
        }
        return -1;
    }

    /** Prints the company in exactly {@link #COMPANY_COLUMNS} characters: its label, its hex identifier, or a dash. */
    private static void printCompanyLabel(Display display, int dataLength) {
        int id = companyId(dataLength);
        int known = companyIndex(id);
        int printed;
        if (known >= 0) {
            String name = COMPANY_NAMES[known];
            printed = Math.min(name.length(), COMPANY_COLUMNS);
            for (int i = 0; i < printed; i++) {
                display.print(name.charAt(i));
            }
        } else if (id >= 0) {
            display.print('x');
            printHexWord(display, id);
            printed = 5;
        } else {
            display.print('-');
            printed = 1;
        }
        for (; printed < COMPANY_COLUMNS; printed++) {
            display.print(' ');
        }
    }

    private static void printCompany(Display display, int dataLength) {
        int id = companyId(dataLength);
        if (id < 0) {
            display.print("(none)");
            return;
        }
        display.print("0x");
        printHexWord(display, id);
        int known = companyIndex(id);
        if (known >= 0) {
            display.print(' ');
            display.print(COMPANY_NAMES[known]);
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

    private static char hexDigit(int value) {
        return (char) (value < 10 ? '0' + value : 'a' + value - 10);
    }

    private static void printHexByte(Display display, int value) {
        display.print(hexDigit(value >> 4));
        display.print(hexDigit(value & 0x0F));
    }

    private static void printHexWord(Display display, int value) {
        printHexByte(display, value >> 8 & 0xFF);
        printHexByte(display, value & 0xFF);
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
