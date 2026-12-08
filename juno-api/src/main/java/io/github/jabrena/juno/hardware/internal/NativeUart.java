package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.serial.Uart;

/**
 * One of the board's numbered hardware serial ports as a {@link Uart}: port {@code n} is the core's {@code Serial n}
 * ({@code Serial1}, {@code Serial2}...). A number the board lacks, or the USB console's, behaves as a line where nothing
 * arrives. The static methods are intrinsics, so this class cannot run, or be mocked, on a desktop JVM; mock
 * {@link Uart} instead.
 */
public final class NativeUart implements Uart {
    private final int port;

    private NativeUart(int port) {
        this.port = port;
    }

    /** The core's {@code Serial port}. Allocates the handle: get it once, at startup, and reuse it. */
    public static Uart of(int port) {
        return new NativeUart(port);
    }

    @Override
    public void begin(int baud) {
        uartBegin(port, baud);
    }

    @Override
    public int available() {
        return uartAvailable(port);
    }

    @Override
    public int read() {
        return uartRead(port);
    }

    @Override
    public void write(int value) {
        uartWrite(port, value);
    }

    @Override
    public int write(byte[] data, int length) {
        return uartWriteBuffer(port, data, length);
    }

    private static native void uartBegin(int port, int baud);

    private static native int uartAvailable(int port);

    private static native int uartRead(int port);

    private static native void uartWrite(int port, int value);

    private static native int uartWriteBuffer(int port, byte[] data, int length);
}
