package io.github.jabrena.juno.api.hardware.battery;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.power.Battery;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/** Shows the Chain Captain's battery level and voltage on its display and over USB serial once per second. */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainBatteryLevel {
    private static final int WIDTH = 240;
    private static final int BAR_X = 20;
    private static final int BAR_Y = 140;
    private static final int BAR_WIDTH = 200;
    private static final int BAR_HEIGHT = 40;
    private static final int LOW_PERCENT = 20;
    private static final int MEDIUM_PERCENT = 50;

    private ChainCaptainBatteryLevel() {
    }

    /** Starts USB serial and the display, then reports the battery level and voltage repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Battery battery = MCU.getBattery();
        display.fillScreen(Display.BLACK);
        display.setCursor(20, 24);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setTextSize(3);
        display.print("Battery");
        display.drawRect(BAR_X - 2, BAR_Y - 2, BAR_WIDTH + 4, BAR_HEIGHT + 4, Display.WHITE);

        while (true) {
            int percent = Math.max(0, Math.min(100, battery.levelPercent()));
            int millivolts = battery.voltageMillivolts();
            show(display, percent, millivolts);
            Serial.print("Battery level: ");
            Serial.print(percent);
            Serial.print("% voltage: ");
            Serial.print(millivolts);
            Serial.println(" mV");
            Delay.millis(1000);
        }
    }

    private static void show(Display display, int percent, int millivolts) {
        int color = percent <= LOW_PERCENT ? Display.RED : percent <= MEDIUM_PERCENT ? Display.YELLOW : Display.GREEN;
        display.fillRect(0, 70, WIDTH, 60, Display.BLACK);
        display.setCursor(20, 76);
        display.setTextColor(color, Display.BLACK);
        display.setTextSize(4);
        printNumber(display, percent);
        display.print('%');
        display.setCursor(20, 200);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setTextSize(2);
        printNumber(display, millivolts);
        display.print(" mV   ");
        int filled = BAR_WIDTH * percent / 100;
        display.fillRect(BAR_X, BAR_Y, filled, BAR_HEIGHT, color);
        display.fillRect(BAR_X + filled, BAR_Y, BAR_WIDTH - filled, BAR_HEIGHT, Display.BLACK);
    }

    /** Prints a non-negative number digit by digit, so the loop allocates no String. */
    private static void printNumber(Display display, int value) {
        int divisor = 1;
        while (value / divisor >= 10) {
            divisor *= 10;
        }
        while (divisor > 0) {
            display.print((char) ('0' + value / divisor % 10));
            divisor /= 10;
        }
    }
}
