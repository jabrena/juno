package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;

/**
 * A board button wired from a GPIO to ground, read with the pin's pull-up: low means pressed. The board's buttons are
 * created once, in the static initializer, so {@link io.github.jabrena.juno.hardware.MCU#getButtons()} allocates
 * nothing per call.
 */
public final class NativeButton implements Button {

    /** What {@link io.github.jabrena.juno.hardware.MCU#getButtons()} returns. */
    private static Button[] buttons;

    static {
        buttons = forBoard();
    }

    private final int pin;
    private boolean configured;
    private boolean wasDown;

    private NativeButton(int pin) {
        this.pin = pin;
    }

    /**
     * The board's buttons, in the board's order: on the T-Display-S3, BOOT (GPIO0) then KEY (GPIO14), or on the Chain
     * Captain, A (GPIO1), B (GPIO4), C (GPIO5), then the PMIC-managed power button. The switch is on
     * {@code MCU.getBoardModel()} itself so the compiler folds it and links only the target's arm.
     */
    private static Button[] forBoard() {
        return switch (MCU.getBoardModel()) {
            case LILYGO_T_DISPLAY_S3 -> new Button[] {new NativeButton(0), new NativeButton(14)};
            case M5_CHAIN_CAPTAIN -> new Button[] {new NativeButton(1), new NativeButton(4), new NativeButton(5),
                    new NativeButton(-1)};
            default -> new Button[0];
        };
    }

    /** The buttons the MCU facade hands out. */
    public static Button[] buttons() {
        return buttons;
    }

    /** Makes MCU hand out {@code replacement}: for a whole-program emulator in a test, never on the board. */
    public static void setButtons(Button[] replacement) {
        buttons = replacement;
    }

    @Override
    public boolean isPressed() {
        if (pin == -1) {
            return powerButtonIsPressed();
        }
        if (!configured) {
            NativeGpio.INSTANCE.pinMode(pin, NativeGpio.INSTANCE.getInputPullup());
            configured = true;
        }
        return !NativeGpio.INSTANCE.digitalRead(pin);
    }

    /**
     * The first call only records the starting state: a pin read right after its pull-up is enabled can still be low,
     * and a button held through boot is not a press.
     */
    @Override
    public boolean wasPressed() {
        if (pin == -1) {
            return powerButtonWasPressed();
        }
        if (!configured) {
            wasDown = isPressed();
            return false;
        }
        boolean down = isPressed();
        boolean pressed = down && !wasDown;
        wasDown = down;
        return pressed;
    }

    private native boolean powerButtonIsPressed();

    private native boolean powerButtonWasPressed();
}
