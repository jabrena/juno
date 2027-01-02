package io.github.jabrena.juno.hardware.button;

import io.github.jabrena.juno.hardware.gpio.Gpio;

/**
 * A push button wired from a pin to ground: the pin is configured with the board's pull-up when the button is created,
 * so a released button reads {@code HIGH} and a pressed one {@code LOW}. Create it once, at startup; polling allocates
 * nothing.
 *
 * @since 0.3.0
 */
public final class GpioButton implements Button {
    private final Gpio gpio;
    private final int pin;
    private boolean wasDown;

    /** The button on {@code pin}, read through {@code gpio}; the pin is configured as an input with pull-up here. */
    public GpioButton(Gpio gpio, int pin) {
        this.gpio = gpio;
        this.pin = pin;
        gpio.pinMode(pin, gpio.getInputPullup());
    }

    @Override
    public boolean isPressed() {
        return !gpio.digitalRead(pin);
    }

    @Override
    public boolean wasPressed() {
        boolean down = isPressed();
        boolean pressed = down && !wasDown;
        wasDown = down;
        return pressed;
    }
}
