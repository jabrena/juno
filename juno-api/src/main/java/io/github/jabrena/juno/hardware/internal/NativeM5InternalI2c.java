package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.i2c.I2c;

/**
 * The M5Stack Cardputer's internal I2C bus as an {@link I2c}: the bus M5Unified opens at startup and shares with the
 * keyboard and the Caps on the Cap-Bus, such as Cap LoRa-1262's IO expander. Calls go through M5Unified's own bus
 * object, so the program never opens a second driver on the same pins. The static methods are intrinsics, so this
 * class cannot run, or be mocked, on a desktop JVM; mock {@link I2c} instead. Every operation allocates nothing.
 *
 * @since 0.3.0
 */
public final class NativeM5InternalI2c implements I2c {
    private static final NativeM5InternalI2c INSTANCE = new NativeM5InternalI2c();

    private NativeM5InternalI2c() {
    }

    /** The Cardputer's internal bus. */
    public static I2c i2c() {
        return INSTANCE;
    }

    /** Does nothing: the bus opens with the Cardputer's device, on the first call. */
    @Override
    public void begin() {
    }

    @Override
    public void writeRegister(int address, int register, int value) {
        writeRegisterNative(address, register, value);
    }

    @Override
    public int readRegister(int address, int register) {
        return readRegisterNative(address, register);
    }

    @Override
    public int readRegister16(int address, int register) {
        return readRegister16Native(address, register);
    }

    @Override
    public int write(int address, byte[] data, int length) {
        return writeNative(address, data, length);
    }

    @Override
    public int read(int address, byte[] buffer, int length) {
        return readNative(address, buffer, length);
    }

    private static native void writeRegisterNative(int address, int register, int value);

    private static native int readRegisterNative(int address, int register);

    private static native int readRegister16Native(int address, int register);

    private static native int writeNative(int address, byte[] data, int length);

    private static native int readNative(int address, byte[] buffer, int length);
}
