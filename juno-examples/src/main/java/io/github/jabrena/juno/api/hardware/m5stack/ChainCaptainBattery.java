package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.power.Battery;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Shows the Chain Captain's battery through {@link MCU#getBattery()}: the charge level as a number and a bar, the
 * battery voltage and whether it is charging, on the display and over USB serial once per second. Plugging or
 * unplugging the USB cable changes the charging line.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainBattery {
    private static final int BAR_X = 20;
    private static final int BAR_Y = 92;
    private static final int BAR_WIDTH = 200;
    private static final int BAR_HEIGHT = 32;
    private static final int LOW_PERCENT = 20;
    private static final int MEDIUM_PERCENT = 50;

    private ChainCaptainBattery() {
    }

    /** Starts USB serial and the display, then reports the battery repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Battery battery = MCU.getBattery();
        display.fillScreen(Display.BLACK);
        display.setCursor(20, 12);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.setTextSize(2);
        display.print("Battery");
        display.drawRect(BAR_X - 2, BAR_Y - 2, BAR_WIDTH + 4, BAR_HEIGHT + 4, Display.WHITE);

        while (true) {
            int percent = Math.max(0, Math.min(100, battery.levelPercent()));
            int millivolts = battery.voltageMillivolts();
            boolean charging = battery.isCharging();
            show(display, percent, millivolts, charging);

            Serial.print("Battery level: ");
            Serial.print(percent);
            Serial.print("% voltage: ");
            Serial.print(millivolts);
            Serial.print(" mV charging: ");
            Serial.println(charging ? "yes" : "no");
            Delay.millis(1000);
        }
    }

    private static void show(Display display, int percent, int millivolts, boolean charging) {
        int color = percent <= LOW_PERCENT ? Display.RED : percent <= MEDIUM_PERCENT ? Display.YELLOW : Display.GREEN;
        display.setCursor(20, 44);
        display.setTextColor(color, Display.BLACK);
        display.setTextSize(4);
        printNumber(display, percent, 3);
        display.print('%');

        int filled = BAR_WIDTH * percent / 100;
        display.fillRect(BAR_X, BAR_Y, filled, BAR_HEIGHT, color);
        display.fillRect(BAR_X + filled, BAR_Y, BAR_WIDTH - filled, BAR_HEIGHT, Display.BLACK);

        display.setTextSize(2);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(20, 144);
        display.print("battery ");
        printNumber(display, millivolts, 4);
        display.print(" mV");
        display.setCursor(20, 176);
        display.setTextColor(charging ? Display.GREEN : Display.WHITE, Display.BLACK);
        display.print(charging ? "charging    " : "not charging");
    }

    /** Prints {@code value} right-aligned in {@code digits} characters without allocating a String. */
    private static void printNumber(Display display, int value, int digits) {
        int divisor = 1;
        for (int digit = 1; digit < digits; digit++) {
            divisor *= 10;
        }
        boolean leading = true;
        for (; divisor > 0; divisor /= 10) {
            int digit = value / divisor % 10;
            leading = leading && digit == 0 && divisor > 1;
            display.print(leading ? ' ' : (char) ('0' + digit));
        }
    }
}
