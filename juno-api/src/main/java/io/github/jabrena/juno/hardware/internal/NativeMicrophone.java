package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.audio.Microphone;

/**
 * The Chain Captain microphone, implemented by the M5Unified microphone intrinsics.
 *
 * @since 0.3.0
 */
public final class NativeMicrophone implements Microphone {
    /** What {@link io.github.jabrena.juno.hardware.MCU#getMicrophones()} returns: the Chain Captain has one. */
    private static Microphone[] microphones = {new NativeMicrophone()};

    private NativeMicrophone() {
    }

    /** The microphones the MCU facade hands out. */
    public static Microphone[] microphones() {
        return microphones;
    }

    /** Makes MCU hand out {@code replacement}: for a whole-program emulator in a test, never on the board. */
    public static void setMicrophones(Microphone[] replacement) {
        microphones = replacement;
    }

    @Override
    public native boolean begin();

    @Override
    public native void end();

    @Override
    public native boolean isRecording();

    @Override
    public native boolean record(short[] samples, int sampleCount, int sampleRate);
}
