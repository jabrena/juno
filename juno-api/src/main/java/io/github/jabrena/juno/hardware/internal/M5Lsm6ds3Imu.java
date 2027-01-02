package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.robotics.Accelerometer;
import io.github.jabrena.juno.robotics.Gyroscope;
import io.github.jabrena.juno.robotics.SampleProvider;
import org.jspecify.annotations.Nullable;

/**
 * The CoreP4X's LSM6DS3TR-C IMU on the M5Unified internal I2C bus, behind {@code MCU.getAccelerometer()} and
 * {@code MCU.getGyroscope()}. M5Unified does not know this chip, so this class sets it up itself: +/-8 g and +/-2000
 * degrees per second, both at 208 Hz. The heading is the Z rate integrated on every read, so it drifts over time.
 * Created once, on the first request; reads allocate nothing.
 *
 * @since 0.3.0
 */
public final class M5Lsm6ds3Imu implements Accelerometer, Gyroscope, SampleProvider {
    private static final int PRIMARY_ADDRESS = 0x6A;
    private static final int SECONDARY_ADDRESS = 0x6B;
    private static final int WHO_AM_I_REGISTER = 0x0F;
    private static final int WHO_AM_I = 0x6A;
    private static final int CTRL1_XL = 0x10;
    private static final int CTRL2_G = 0x11;
    private static final int CTRL3_C = 0x12;
    /** 208 Hz, +/-8 g. */
    private static final int ACC_208_HZ_8_G = 0x5C;
    /** 208 Hz, +/-2000 degrees per second. */
    private static final int GYR_208_HZ_2000_DPS = 0x5C;
    /** Both bytes of a reading come from one sample, and a two-byte read advances the register address. */
    private static final int BLOCK_DATA_UPDATE_AND_INCREMENT = 0x44;
    private static final int ACC_X = 0x28;
    private static final int GYR_X = 0x22;
    private static final int CALIBRATION_SAMPLES = 64;
    private static final int FULL_TURN_MILLIDEGREES = 360_000;
    /** The datasheet's sensitivity at +/-8 g: 0.244 mg per step. */
    private static final float ACC_METRES_PER_SECOND_SQUARED_PER_LSB = 0.000244f * 9.80665f;
    /** The datasheet's sensitivity at +/-2000 degrees per second: 70 millidegrees per second per step. */
    private static final float GYR_DEGREES_PER_SECOND_PER_LSB = 0.070f;

    private static @Nullable M5Lsm6ds3Imu instance;

    private final I2c i2c;
    private final Clock clock;
    private final int address;
    private int gyroBiasZ;
    private int gyroRateZ;
    private int headingMillidegrees;
    private int lastMillis;

    /** The IMU on {@code i2c}; collaborators may be mocks in a unit test. */
    public M5Lsm6ds3Imu(I2c i2c, Clock clock) {
        this.i2c = i2c;
        this.clock = clock;
        this.address = findAddress(i2c);
        i2c.writeRegister(address, CTRL3_C, BLOCK_DATA_UPDATE_AND_INCREMENT);
        i2c.writeRegister(address, CTRL1_XL, ACC_208_HZ_8_G);
        i2c.writeRegister(address, CTRL2_G, GYR_208_HZ_2000_DPS);
        this.lastMillis = clock.millis();
    }

    /** The board's IMU, created on the first call over the internal bus and the board clock. */
    public static M5Lsm6ds3Imu imu() {
        M5Lsm6ds3Imu imu = instance;
        if (imu == null) {
            imu = new M5Lsm6ds3Imu(NativeM5InternalI2c.i2c(), NativeClock.clock());
            instance = imu;
        }
        return imu;
    }

    private static int findAddress(I2c i2c) {
        if (i2c.readRegister(PRIMARY_ADDRESS, WHO_AM_I_REGISTER) == WHO_AM_I) {
            return PRIMARY_ADDRESS;
        }
        if (i2c.readRegister(SECONDARY_ADDRESS, WHO_AM_I_REGISTER) == WHO_AM_I) {
            return SECONDARY_ADDRESS;
        }
        throw new IllegalStateException("LSM6DS3TR-C did not answer on the internal I2C bus");
    }

    /** Returns the board's X acceleration in whole metres per second squared. */
    @Override
    public int getXAccel() {
        return (int) boardX(ACC_X);
    }

    /** Returns the board's Y acceleration in whole metres per second squared. */
    @Override
    public int getYAccel() {
        return (int) boardY(ACC_X);
    }

    /** Returns the board's Z acceleration in whole metres per second squared: about +9 when it lies face up. */
    @Override
    public int getZAccel() {
        return (int) boardZ(ACC_X);
    }

    /** Three elements: X, Y and Z acceleration in metres per second squared. */
    @Override
    public int sampleSize() {
        return 3;
    }

    /** Writes the board's X, Y and Z acceleration in metres per second squared into the caller-owned buffer. */
    @Override
    public void fetchSample(float[] sample, int offset) {
        sample[offset] = boardX(ACC_X);
        sample[offset + 1] = boardY(ACC_X);
        sample[offset + 2] = boardZ(ACC_X);
    }

    /** Returns the heading in clockwise whole degrees, seen from above with the board face up, modulo 360. */
    @Override
    public int getAngle() {
        integrate();
        return headingMillidegrees / 1000;
    }

    /** Returns the clockwise angular velocity about the board's vertical axis in degrees per second. */
    @Override
    public float getAngularVelocity() {
        integrate();
        return gyroRateZ * GYR_DEGREES_PER_SECOND_PER_LSB;
    }

    /** Averages 64 readings of the stationary Z rate as the offset to subtract; keep the board still meanwhile. */
    @Override
    public void recalibrateOffset() {
        int sum = 0;
        for (int sample = 0; sample < CALIBRATION_SAMPLES; sample++) {
            sum += chipZ(GYR_X);
        }
        gyroBiasZ = sum / CALIBRATION_SAMPLES;
        lastMillis = clock.millis();
    }

    /** Resets the integrated heading to zero. */
    @Override
    public void reset() {
        headingMillidegrees = 0;
        lastMillis = clock.millis();
    }

    /**
     * Reads the Z rate and adds its rotation since the previous read. The chip's Z axis points down when the board is
     * face up, so a clockwise turn seen from above is a positive chip Z rate.
     */
    private void integrate() {
        int now = clock.millis();
        int elapsed = now - lastMillis;
        lastMillis = now;
        gyroRateZ = chipZ(GYR_X) - gyroBiasZ;
        int rateMillidegreesPerSecond = (int) (gyroRateZ * GYR_DEGREES_PER_SECOND_PER_LSB * 1000f);
        int heading = (headingMillidegrees + rateMillidegreesPerSecond * elapsed / 1000) % FULL_TURN_MILLIDEGREES;
        headingMillidegrees = heading < 0 ? heading + FULL_TURN_MILLIDEGREES : heading;
    }

    private float boardX(int base) {
        return -signed(i2c.readRegister16(address, base + 2)) * ACC_METRES_PER_SECOND_SQUARED_PER_LSB;
    }

    private float boardY(int base) {
        return -signed(i2c.readRegister16(address, base)) * ACC_METRES_PER_SECOND_SQUARED_PER_LSB;
    }

    private float boardZ(int base) {
        return -chipZ(base) * ACC_METRES_PER_SECOND_SQUARED_PER_LSB;
    }

    private int chipZ(int base) {
        return signed(i2c.readRegister16(address, base + 4));
    }

    private static int signed(int word) {
        return (short) word;
    }
}
