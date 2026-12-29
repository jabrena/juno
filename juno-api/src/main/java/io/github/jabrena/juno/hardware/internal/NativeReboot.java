package io.github.jabrena.juno.hardware.internal;

/** The reset behind {@link io.github.jabrena.juno.hardware.MCU#reboot(int)}, which programs call instead. */
public final class NativeReboot {
    private NativeReboot() {
    }

    /** Restarts the microcontroller at once; on the board it does not return. */
    public static native void reboot();
}
