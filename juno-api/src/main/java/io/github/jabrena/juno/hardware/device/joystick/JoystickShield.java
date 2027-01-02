package io.github.jabrena.juno.hardware.device.joystick;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.button.GpioButton;
import io.github.jabrena.juno.hardware.gpio.Gpio;

/**
 * Driver for the common "JoyStick Shield V1.A" (Funduino): a two-axis analog thumbstick that also clicks, four large
 * buttons A, B, C and D, and two small buttons E and F, wired for the shield's fixed pinout:
 *
 * <pre>
 *   A  D2      E  D6      X axis  A0
 *   B  D3      F  D7      Y axis  A1
 *   C  D4      K  D8 (thumbstick pressed)
 *   D  D5
 * </pre>
 *
 * <p>Every button connects its pin to ground, so it reads {@code LOW} while pressed; the pins are configured with the
 * board's pull-up, so a released button never floats. Each one is a {@link Button}, the interface a board's own
 * buttons implement. The axes read the thumbstick's potentiometers as raw ADC values: about the middle of the range at
 * rest, lower to the left ({@code X}) or down ({@code Y}), higher to the right or up. Set the shield's {@code 3V3/5V}
 * switch to the board's logic voltage ({@code 5V} on an UNO) so the axes span the whole range.
 *
 * <p>The shield needs no compiler intrinsic: it is built from {@link Gpio} alone. Create it once, at startup; polling
 * allocates nothing.
 *
 * @since 0.3.0
 */
public final class JoystickShield {
    private final Gpio gpio;
    private final int pinX;
    private final int pinY;
    private final Button buttonA;
    private final Button buttonB;
    private final Button buttonC;
    private final Button buttonD;
    private final Button buttonE;
    private final Button buttonF;
    private final Button joystickButton;

    /** A shield on the board's own pins ({@link MCU#getGpio()}). Create it once, at startup, and share it. */
    public JoystickShield() {
        this(MCU.getGpio());
    }

    /**
     * A shield read through {@code gpio}: a mocked one in a unit test. Its seven button pins are configured as inputs
     * with pull-ups here, and its two axis pins as inputs.
     */
    public JoystickShield(Gpio gpio) {
        this.gpio = gpio;
        pinX = gpio.analogPin("A0");
        pinY = gpio.analogPin("A1");
        gpio.pinMode(pinX, gpio.getInput());
        gpio.pinMode(pinY, gpio.getInput());
        buttonA = new GpioButton(gpio, gpio.digitalPin("D2"));
        buttonB = new GpioButton(gpio, gpio.digitalPin("D3"));
        buttonC = new GpioButton(gpio, gpio.digitalPin("D4"));
        buttonD = new GpioButton(gpio, gpio.digitalPin("D5"));
        buttonE = new GpioButton(gpio, gpio.digitalPin("D6"));
        buttonF = new GpioButton(gpio, gpio.digitalPin("D7"));
        joystickButton = new GpioButton(gpio, gpio.digitalPin("D8"));
    }

    /** The thumbstick's horizontal position, the raw ADC reading of {@code A0}: higher to the right. */
    public int readX() {
        return gpio.analogRead(pinX);
    }

    /** The thumbstick's vertical position, the raw ADC reading of {@code A1}: higher up. */
    public int readY() {
        return gpio.analogRead(pinY);
    }

    /** Button A (top, on {@code D2}); the same object on every call. */
    public Button getButtonA() {
        return buttonA;
    }

    /** Button B (right, on {@code D3}); the same object on every call. */
    public Button getButtonB() {
        return buttonB;
    }

    /** Button C (bottom, on {@code D4}); the same object on every call. */
    public Button getButtonC() {
        return buttonC;
    }

    /** Button D (left, on {@code D5}); the same object on every call. */
    public Button getButtonD() {
        return buttonD;
    }

    /** Small button E (on {@code D6}); the same object on every call. */
    public Button getButtonE() {
        return buttonE;
    }

    /** Small button F (on {@code D7}); the same object on every call. */
    public Button getButtonF() {
        return buttonF;
    }

    /** The thumbstick pressed down, button K (on {@code D8}); the same object on every call. */
    public Button getJoystickButton() {
        return joystickButton;
    }
}
