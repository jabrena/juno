package io.github.jabrena.juno.hardware.internal;

/** Test-only stand-in for the reset intrinsic: it counts the resets, and returns, which the board never does. */
public final class NativeReboot {
    public static int reboots;

    private NativeReboot() {
    }

    public static void reboot() {
        reboots++;
    }
}
