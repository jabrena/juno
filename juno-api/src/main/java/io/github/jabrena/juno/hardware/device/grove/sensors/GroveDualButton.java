package io.github.jabrena.juno.hardware.device.grove.sensors;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.robotics.SampleProvider;

/**
 * Seeed's <a href="https://wiki.seeedstudio.com/Grove-Dual-Button/">Grove Dual Button</a>: two push buttons on one
 * Grove digital socket, one on each signal wire. A button reads {@code LOW} while it is pressed and {@code HIGH} when
 * released; the pins are configured with the board's pull-up so a released button never floats. Polling allocates
 * nothing.
 *
 * <pre>
 *    Grove digital socket    Grove cable        Dual Button module
 *   +-----------------+
 *   | SIG  (1st pin)  |---- yellow --------------- button 1
 *   | 2nd  (2nd pin)  |---- white  --------------- button 2
 *   | VCC  3V3 or 5V  |---- red    --------------- VCC
 *   | GND             |---- black  --------------- GND
 *   +-----------------+
 * </pre>
 *
 * <p>On a Grove Base Hat the socket's two pins come from its getters, for the {@code D5} socket
 * {@code new GroveDualButton(hat.getD5(), hat.getD6())}.
 */
public final class GroveDualButton implements SampleProvider {
    private final Gpio gpio;
    private final int button1Pin;
    private final int button2Pin;

    /** The module on the board's own pins ({@link MCU#getGpio()}); see {@link #GroveDualButton(Gpio, int, int)}. */
    public GroveDualButton(int button1Pin, int button2Pin) {
        this(MCU.getGpio(), button1Pin, button2Pin);
    }

    /**
     * The module on a socket whose first wire is {@code button1Pin} and second wire is {@code button2Pin}, read
     * through {@code gpio}; both pins are configured as inputs with pull-ups here. Create it once, at startup.
     */
    public GroveDualButton(Gpio gpio, int button1Pin, int button2Pin) {
        this.gpio = gpio;
        this.button1Pin = button1Pin;
        this.button2Pin = button2Pin;
        gpio.pinMode(button1Pin, gpio.getInputPullup());
        gpio.pinMode(button2Pin, gpio.getInputPullup());
    }

    /** Whether button 1, on the socket's first ({@code SIG}, yellow) wire, is held down. */
    public boolean isButton1Pressed() {
        return !gpio.digitalRead(button1Pin);
    }

    /** Whether button 2, on the socket's second (white) wire, is held down. */
    public boolean isButton2Pressed() {
        return !gpio.digitalRead(button2Pin);
    }

    /** Returns 2: button 1, then button 2. */
    @Override
    public int sampleSize() {
        return 2;
    }

    /** Writes 1 for a pressed button and 0 for a released one: button 1 at {@code offset}, button 2 after it. */
    @Override
    public void fetchSample(float[] sample, int offset) {
        sample[offset] = isButton1Pressed() ? 1f : 0f;
        sample[offset + 1] = isButton2Pressed() ? 1f : 0f;
    }
}
