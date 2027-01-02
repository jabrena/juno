package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.ota.Ota;

/**
 * The board's {@link Ota}: each method is an intrinsic the compiler lowers to the ESP32 core's {@code Update} library
 * and ESP-IDF's OTA calls, or to the Portenta bootloader's QSPI update file, so it has no Java body and cannot run, or be mocked, on a desktop JVM. Mock {@link Ota}
 * instead.
 *
 * @since 0.3.0
 */
public final class NativeOta implements Ota {
    /** The board's OTA updater: the only instance. */
    public static final NativeOta INSTANCE;

    /**
     * What {@link io.github.jabrena.juno.hardware.MCU#getOta()} returns: the board's updater, unless a whole-program
     * emulator in a test replaced it.
     */
    private static Ota ota;

    static {
        INSTANCE = new NativeOta();
        ota = INSTANCE;
    }

    private NativeOta() {
    }

    /** The updater {@link io.github.jabrena.juno.hardware.MCU#getOta()} hands out. */
    public static Ota ota() {
        return ota;
    }

    /**
     * Makes {@link io.github.jabrena.juno.hardware.MCU#getOta()} hand out {@code replacement}: for a whole-program
     * emulator in a test, never on the board.
     */
    public static void setOta(Ota replacement) {
        ota = replacement;
    }

    @Override
    public native int begin(int size);

    @Override
    public native int write(byte[] buffer, int length);

    @Override
    public native int end(String sha256);

    @Override
    public native void abort();

    @Override
    public native boolean isPendingVerify();

    @Override
    public native void confirm();

    @Override
    public native void rollback();

    /** The restart every program can ask for, which boots the image {@link #end} selected. */
    @Override
    public void restart() {
        NativeReboot.reboot();
    }

    @Override
    public native int runningSlot();
}
