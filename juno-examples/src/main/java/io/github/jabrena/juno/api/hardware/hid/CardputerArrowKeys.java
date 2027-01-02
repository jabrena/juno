package io.github.jabrena.juno.api.hardware.hid;

import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;

/**
 * The M5Stack Cardputer keys the slide clicker listens to: the four keys printed with arrows, on the right of the
 * bottom two rows, and Fn + esc, esc being the top-left key.
 *
 * <pre>
 *  `/esc                                       ;  up
 *                                          ,  .  /
 *                                       left down right
 * </pre>
 *
 * <p>The Cardputer reports a key held with Shift as its shifted character ({@code :}, {@code <}, {@code >},
 * {@code ?}, {@code ~}), so those count as the same key; every other key maps to nothing.
 *
 * @since 0.3.0
 */
final class CardputerArrowKeys {
    /** No arrow key. */
    static final int NONE = 0;

    /** The ASCII escape character, in case the Cardputer reports esc as one. */
    private static final int ESC = 27;

    private CardputerArrowKeys() {
    }

    /**
     * The arrow for the keys {@code keyboard} holds now: the first arrow key decides; {@link #NONE} when no arrow key
     * is pressed.
     */
    static int arrowFor(Keyboard keyboard) {
        if (!keyboard.isPressed()) {
            return NONE;
        }
        int keys = keyboard.keyCount();
        for (int index = 0; index < keys; index++) {
            int arrow = arrowFor(keyboard.keyAt(index));
            if (arrow != NONE) {
                return arrow;
            }
        }
        return NONE;
    }

    /** The arrow for one key the Cardputer reports, or {@link #NONE} for any other key. */
    static int arrowFor(int key) {
        return switch (key) {
            case ';', ':' -> BluetoothKeyboard.UP_ARROW;
            case ',', '<' -> BluetoothKeyboard.LEFT_ARROW;
            case '.', '>' -> BluetoothKeyboard.DOWN_ARROW;
            case '/', '?' -> BluetoothKeyboard.RIGHT_ARROW;
            default -> NONE;
        };
    }

    /**
     * Whether {@code keyboard} holds Fn and esc, the top-left key, reported as {@code `} (or {@code ~} with Shift).
     * Esc alone, without Fn, is no key to the clicker.
     */
    static boolean isEscape(Keyboard keyboard) {
        if (!keyboard.isFnPressed()) {
            return false;
        }
        int keys = keyboard.keyCount();
        for (int index = 0; index < keys; index++) {
            int key = keyboard.keyAt(index);
            if (key == '`' || key == '~' || key == ESC) {
                return true;
            }
        }
        return false;
    }
}
