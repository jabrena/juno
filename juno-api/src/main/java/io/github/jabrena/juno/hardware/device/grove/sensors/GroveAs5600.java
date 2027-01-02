package io.github.jabrena.juno.hardware.device.grove.sensors;

import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.robotics.Encoder;
import io.github.jabrena.juno.robotics.SampleProvider;

/**
 * Reads Seeed's <a href="https://wiki.seeedstudio.com/Grove-12-bit-Magnetic-Rotary-Position-Sensor-AS5600/">Grove
 * 12-bit Magnetic Rotary Position Sensor (AS5600)</a> over I2C, at address {@code 0x36}: the angle of a diametric
 * magnet held over the chip, 4096 steps per turn. The constructor starts the bus; after that the driver allocates
 * nothing.
 *
 * <p>Which way the angle grows is set on the module, not in software: a slide switch drives the chip's {@code DIR}
 * pin. Seen from the magnet's side, looking down at the chip:
 *
 * <pre>
 *   Slider   DIR pin   The angle grows as the magnet turns (seen from above)
 *   ------   -------   -----------------------------------------------------
 *   CW       GND       clockwise           0 -&gt; 90 -&gt; 180 -&gt; 270 -&gt; 0, turning right
 *   CCW      3V3       counter-clockwise   0 -&gt; 90 -&gt; 180 -&gt; 270 -&gt; 0, turning left
 *
 *   Grove AS5600 module v1.0, front:
 *   +--------------------------------------------------------+
 *   |  +-----+                                      GND  [=]  |
 *   |  |     |= GND                                 3V3  [=]  |
 *   |  |Grove|= VCC                                 PGO  [=]  |
 *   |  |     |= SDA      CW  ^  [|=|]  slide        SDA  [=]  |
 *   |  |     |= SCL          |  [| |]  switch       SCL  [=]  |
 *   |  +-----+          CCW  v  [|_|]               OUT  [=]  |
 *   |                              [o o o]  CCW/CW jumper    |
 *   +--------------------------------------------------------+
 * </pre>
 *
 * <p>Slide the switch up for {@code CW} and down for {@code CCW}. Set it to {@code CCW} for the
 * counter-clockwise-positive convention that {@link SampleProvider} and the robotics drives use; {@code CW} counts the
 * other way. The chip reads {@code DIR} continuously, so a change takes effect at once, but the angle then jumps to its
 * mirror value: reset the {@link Encoder} count afterwards. The magnet must be a diametrically magnetized disc;
 * {@link #isMagnetDetected()} and {@link #automaticGain()} help to set its height.
 *
 * <p>As an {@link Encoder} it unwraps the angle into a count of degrees across turns. It works out each step from the
 * previous reading, so it must be polled at least twice per half turn of the magnet.
 *
 * @since 0.3.0
 */
public final class GroveAs5600 implements SampleProvider, Encoder {
    /** The AS5600's fixed I2C address. */
    public static final int ADDRESS = 0x36;
    /** Steps in one full turn: the angle registers hold 12 bits. */
    public static final int STEPS_PER_TURN = 4096;
    /** {@link #status()} bit: a magnet is detected. */
    public static final int MAGNET_DETECTED = 0x20;
    /** {@link #status()} bit: the magnet is too weak, too far from the chip. */
    public static final int MAGNET_TOO_WEAK = 0x10;
    /** {@link #status()} bit: the magnet is too strong, too close to the chip. */
    public static final int MAGNET_TOO_STRONG = 0x08;

    private static final int NO_ANSWER = -1;
    private static final int STATUS = 0x0B;
    private static final int RAW_ANGLE = 0x0C;
    private static final int ANGLE = 0x0E;
    private static final int AGC = 0x1A;
    private static final int TWELVE_BITS = 0x0FFF;
    private static final int HALF_TURN = STEPS_PER_TURN / 2;
    private static final int DEGREES_PER_TURN = 360;

    private final I2c i2c;
    private int lastSteps = NO_ANSWER;
    private int totalSteps;

    /**
     * The sensor on {@code i2c}, such as a Grove Base Hat's {@code getI2c()}: starts that bus. Create it once, at
     * startup.
     */
    public GroveAs5600(I2c i2c) {
        this.i2c = i2c;
        i2c.begin();
    }

    /** Whether the sensor answers on the bus. */
    public boolean isConnected() {
        return status() != NO_ANSWER;
    }

    /**
     * The status register: {@link #MAGNET_DETECTED}, {@link #MAGNET_TOO_WEAK} and {@link #MAGNET_TOO_STRONG} bits,
     * or -1 when the sensor does not answer.
     */
    public int status() {
        return i2c.readRegister(ADDRESS, STATUS);
    }

    /** Whether the sensor answers and sees a magnet. */
    public boolean isMagnetDetected() {
        int status = status();
        return status != NO_ANSWER && (status & MAGNET_DETECTED) != 0;
    }

    /** The unscaled angle, 0 to 4095, or -1 when the sensor does not answer. */
    public int rawAngle() {
        return readTwelveBits(RAW_ANGLE);
    }

    /**
     * The angle, 0 to 4095, scaled to the start and stop positions programmed in the chip (the full turn by default),
     * or -1 when the sensor does not answer.
     */
    public int angle() {
        return readTwelveBits(ANGLE);
    }

    /**
     * The automatic gain the chip applies to hold the magnet's field: about the middle of its range when the magnet
     * sits at the right distance, or -1 when the sensor does not answer.
     */
    public int automaticGain() {
        return i2c.readRegister(ADDRESS, AGC);
    }

    /** The angle in degrees, 0 to below 360, or {@link Float#NaN} when the sensor does not answer. */
    public float getDegrees() {
        int steps = angle();
        return steps == NO_ANSWER ? Float.NaN : steps * (float) DEGREES_PER_TURN / STEPS_PER_TURN;
    }

    /** Returns 1: the angle in degrees. */
    @Override
    public int sampleSize() {
        return 1;
    }

    /** Writes the angle in degrees at {@code offset}, or {@link Float#NaN} when the sensor does not answer. */
    @Override
    public void fetchSample(float[] sample, int offset) {
        sample[offset] = getDegrees();
    }

    /**
     * The degrees turned since construction or {@link #resetTachoCount()}, across full turns: positive in the direction
     * the {@code CW}/{@code CCW} switch selects, negative the other way. It counts only while the chip detects the
     * magnet ({@link #isMagnetDetected()}), so a missing magnet's noise adds nothing; when the magnet comes back, its new
     * position is the reference, and any turn made without it is not counted.
     */
    @Override
    public int getTachoCount() {
        track();
        return (int) ((long) totalSteps * DEGREES_PER_TURN / STEPS_PER_TURN);
    }

    /** Makes the current position the count's zero; with no magnet detected, the position where it next appears. */
    @Override
    public void resetTachoCount() {
        totalSteps = 0;
        lastSteps = magnetSteps();
    }

    private void track() {
        int steps = magnetSteps();
        if (steps != NO_ANSWER && lastSteps != NO_ANSWER) {
            int delta = steps - lastSteps;
            if (delta > HALF_TURN) {
                delta -= STEPS_PER_TURN;
            } else if (delta < -HALF_TURN) {
                delta += STEPS_PER_TURN;
            }
            totalSteps += delta;
        }
        lastSteps = steps;
    }

    /**
     * The unscaled angle when the chip detects the magnet, else -1. The raw register has no hysteresis at the 360-degree
     * limit, unlike {@link #angle()}, so a step across zero counts exactly.
     */
    private int magnetSteps() {
        return isMagnetDetected() ? rawAngle() : NO_ANSWER;
    }

    /** The register pair at {@code register}, high byte first, as {@code readRegister16} returns it low byte first. */
    private int readTwelveBits(int register) {
        int bytes = i2c.readRegister16(ADDRESS, register);
        if (bytes == NO_ANSWER) {
            return NO_ANSWER;
        }
        return (((bytes & 0xFF) << 8) | ((bytes >>> 8) & 0xFF)) & TWELVE_BITS;
    }
}
