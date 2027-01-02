package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.i2c.I2c;

/**
 * One of the board's numbered I2C buses as an {@link I2c}: bus {@code n} is the core's {@code Wire n} ({@code Wire},
 * {@code Wire1}, {@code Wire2}...), which a carrier or HAT reaches when its sockets are not on the board's primary bus
 * ({@link io.github.jabrena.juno.hardware.MCU#getI2c()}). A number the board lacks behaves as a bus where no device
 * answers. The static methods are intrinsics, so this class cannot run, or be mocked, on a desktop JVM; mock
 * {@link I2c} instead.
 *
 * @since 0.3.0
 */
public final class NativeI2cBus implements I2c {
    private final int bus;

    private NativeI2cBus(int bus) {
        this.bus = bus;
    }

    /** The core's {@code Wire bus}. Allocates the handle: get it once, at startup, and reuse it. */
    public static I2c of(int bus) {
        return new NativeI2cBus(bus);
    }

    @Override
    public void begin() {
        busBegin(bus);
    }

    @Override
    public void writeRegister(int address, int register, int value) {
        busWriteRegister(bus, address, register, value);
    }

    @Override
    public int readRegister(int address, int register) {
        return busReadRegister(bus, address, register);
    }

    @Override
    public int readRegister16(int address, int register) {
        return busReadRegister16(bus, address, register);
    }

    @Override
    public int write(int address, byte[] data, int length) {
        return busWrite(bus, address, data, length);
    }

    @Override
    public int read(int address, byte[] buffer, int length) {
        return busRead(bus, address, buffer, length);
    }

    private static native void busBegin(int bus);

    private static native void busWriteRegister(int bus, int address, int register, int value);

    private static native int busReadRegister(int bus, int address, int register);

    private static native int busReadRegister16(int bus, int address, int register);

    private static native int busWrite(int bus, int address, byte[] data, int length);

    private static native int busRead(int bus, int address, byte[] buffer, int length);
}
