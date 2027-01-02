package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;
import io.github.jabrena.juno.util.Delay;

/**
 * Paints on the CoreP4X's display with up to five fingers through {@link MCU#getTouchScreen()}, one colour per finger, and
 * prints how many fingers are down and where the first one is. Touch the bar at the top to clear the screen.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xTouchPaint {
    private static final int BAR_HEIGHT = 48;
    private static final int DOT = 12;
    private static final int[] COLORS = {Display.RED, Display.GREEN, Display.CYAN, Display.YELLOW, Display.WHITE};

    private CoreP4xTouchPaint() {
    }

    /** Samples the panel and paints a dot under every finger. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        MultiTouchScreen touch = MCU.getTouchScreen();
        clear(display);
        Serial.print("display ");
        Serial.print(display.width());
        Serial.print('x');
        Serial.println(display.height());

        int lastCount = 0;
        while (true) {
            boolean pressed = touch.readTouch();
            int count = touch.touchCount();
            if (pressed && touch.touchY() < BAR_HEIGHT) {
                clear(display);
            } else {
                for (int finger = 0; finger < count; finger++) {
                    display.fillRect(touch.touchX(finger) - DOT / 2, touch.touchY(finger) - DOT / 2, DOT, DOT,
                            COLORS[finger]);
                }
            }
            if (count != lastCount) {
                report(touch, count);
                lastCount = count;
            }
            Delay.millis(10);
        }
    }

    private static void report(MultiTouchScreen touch, int count) {
        Serial.print("fingers ");
        Serial.print(count);
        if (count > 0) {
            Serial.print(" first at ");
            Serial.print(touch.touchX());
            Serial.print(',');
            Serial.print(touch.touchY());
        }
        Serial.println("");
    }

    private static void clear(Display display) {
        display.fillScreen(Display.BLACK);
        display.fillRect(0, 0, display.width(), BAR_HEIGHT, Display.BLUE);
        display.setCursor(12, 16);
        display.setTextColor(Display.WHITE, Display.BLUE);
        display.setTextSize(2);
        display.print("Touch here to clear");
    }
}
