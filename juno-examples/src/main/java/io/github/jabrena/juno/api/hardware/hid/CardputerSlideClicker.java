package io.github.jabrena.juno.api.hardware.hid;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Turns the M5Stack Cardputer into a wireless presentation clicker. It pairs with a laptop as a Bluetooth keyboard
 * named {@value #NAME}; then the four keys printed with arrows send the laptop the matching arrow key: {@code ;} Up,
 * {@code ,} Left, {@code .} Down and {@code /} Right, which move between slides in either direction. Every other key
 * does nothing, except Fn + esc (esc is the top-left key), which unpairs. {@link CardputerArrowKeys} maps the keys.
 *
 * <p>Pair it once from the laptop's Bluetooth settings, as any keyboard; it advertises again after a disconnect, so
 * the laptop reconnects by itself. Fn + esc drops the laptop, forgets its pairing and shows {@code Pairing...} again,
 * ready for the same laptop, once it has removed {@value #NAME} too, or for another one.
 *
 * <p>The screen shows the state, {@code Pairing...} until a laptop connects and {@code Paired} after, above the four
 * arrows, the one sent last highlighted; each key is also printed over USB serial. One key press is one arrow: holding
 * a key, or pressing another while holding it, sends nothing more until every key is released.
 *
 * @since 0.3.0
 */
@Board(M5StackCardputerBoard.class)
public final class CardputerSlideClicker {
    private static final String NAME = "Juno Clicker";
    private static final int POLL_MILLIS = 10;

    /** Half the horizontal distance between the left and right keys' centres, and the up and down keys' distance. */
    private static final int ARROW_SPACING = 26;
    private static final int ARROW_SIZE = 9;

    private CardputerSlideClicker() {
    }

    /**
     * Advertises the Bluetooth keyboard, then polls the Cardputer's keyboard forever, sending an arrow per key press.
     *
     * @param args ignored; Juno programs do not receive command-line arguments
     */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        BluetoothKeyboard clicker = MCU.getBluetoothKeyboard();
        clicker.begin(NAME);
        Serial.println("Juno Clicker: pair \"Juno Clicker\" from the laptop's Bluetooth settings");

        Display display = MCU.getDisplay();
        Keyboard keyboard = MCU.getKeyboard();
        boolean paired = clicker.isConnected();
        // Armed once every key is up; the first arrow key or Fn + esc of the next press acts, and disarms it.
        boolean armed = true;
        int lastArrow = CardputerArrowKeys.NONE;
        drawScreen(display, paired, lastArrow);

        while (true) {
            keyboard.update();
            if (!keyboard.isPressed()) {
                armed = true;
            } else if (armed && CardputerArrowKeys.isEscape(keyboard)) {
                armed = false;
                clicker.unpair();
                lastArrow = CardputerArrowKeys.NONE;
                Serial.println("Unpaired: remove \"Juno Clicker\" on the laptop too, then pair again");
                drawScreen(display, paired, lastArrow);
            } else if (armed) {
                int arrow = CardputerArrowKeys.arrowFor(keyboard);
                if (arrow != CardputerArrowKeys.NONE) {
                    armed = false;
                    if (clicker.isConnected()) {
                        clicker.write(arrow);
                        lastArrow = arrow;
                        Serial.println(arrowName(arrow));
                    } else {
                        Serial.println("Not connected: pair \"Juno Clicker\" first");
                    }
                    drawScreen(display, paired, lastArrow);
                }
            }

            boolean nowPaired = clicker.isConnected();
            if (nowPaired != paired) {
                paired = nowPaired;
                Serial.println(paired ? "Paired" : "Pairing...");
                drawScreen(display, paired, lastArrow);
            }
            Delay.millis(POLL_MILLIS);
        }
    }

    private static String arrowName(int arrow) {
        if (arrow == BluetoothKeyboard.UP_ARROW) {
            return "Up";
        }
        if (arrow == BluetoothKeyboard.DOWN_ARROW) {
            return "Down";
        }
        return arrow == BluetoothKeyboard.LEFT_ARROW ? "Left" : "Right";
    }

    /** The pairing state and the unpair hint on top, then the four arrows as a cross, the one sent last highlighted. */
    private static void drawScreen(Display display, boolean paired, int lastArrow) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(8, 8);
        if (paired) {
            display.setTextColor(Display.GREEN, Display.BLACK);
            display.print("Paired");
        } else {
            display.setTextColor(Display.YELLOW, Display.BLACK);
            display.print("Pairing...");
        }
        display.setTextSize(1);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(display.width() - 96, 12);
        display.print("Fn+esc: unpair");

        int cx = display.width() / 2;
        int cy = 32 + (display.height() - 32) / 2;
        drawKey(display, cx, cy - ARROW_SPACING, 0, -1, ';', lastArrow == BluetoothKeyboard.UP_ARROW);
        drawKey(display, cx, cy + ARROW_SPACING, 0, 1, '.', lastArrow == BluetoothKeyboard.DOWN_ARROW);
        drawKey(display, cx - 2 * ARROW_SPACING, cy, -1, 0, ',', lastArrow == BluetoothKeyboard.LEFT_ARROW);
        drawKey(display, cx + 2 * ARROW_SPACING, cy, 1, 0, '/', lastArrow == BluetoothKeyboard.RIGHT_ARROW);
    }

    /** One key: a framed box centred on ({@code cx}, {@code cy}) with its arrow and, in a corner, its character. */
    private static void drawKey(Display display, int cx, int cy, int dx, int dy, char label, boolean highlighted) {
        int halfWidth = ARROW_SPACING - 4;
        int halfHeight = ARROW_SPACING / 2 - 1;
        int background = highlighted ? Display.BLUE : Display.BLACK;
        display.fillRect(cx - halfWidth, cy - halfHeight, 2 * halfWidth, 2 * halfHeight, background);
        display.drawRect(cx - halfWidth, cy - halfHeight, 2 * halfWidth, 2 * halfHeight, Display.WHITE);
        drawArrow(display, cx, cy, dx, dy, Display.WHITE);
        display.setTextSize(1);
        display.setTextColor(Display.CYAN, background);
        display.setCursor(cx - halfWidth + 3, cy - halfHeight + 2);
        display.print(label);
    }

    /**
     * A filled arrow centred on ({@code cx}, {@code cy}) pointing along ({@code dx}, {@code dy}), one of the four
     * directions: a triangular head {@link #ARROW_SIZE} long, then a shaft as long and two thirds as thick.
     */
    private static void drawArrow(Display display, int cx, int cy, int dx, int dy, int color) {
        int size = ARROW_SIZE;
        int thickness = size * 2 / 3;
        if (dx != 0) {
            int tip = cx + dx * size;
            for (int step = 0; step <= size; step++) {
                display.fillRect(tip - dx * step, cy - step, 1, 2 * step + 1, color);
            }
            display.fillRect(dx > 0 ? cx - size : cx, cy - thickness / 2, size, thickness, color);
        } else {
            int tip = cy + dy * size;
            for (int step = 0; step <= size; step++) {
                display.fillRect(cx - step, tip - dy * step, 2 * step + 1, 1, color);
            }
            display.fillRect(cx - thickness / 2, dy > 0 ? cy - size : cy, thickness, size, color);
        }
    }
}
