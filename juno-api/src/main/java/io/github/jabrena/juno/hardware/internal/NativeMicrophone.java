package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.audio.Microphone;

/** The Chain Captain microphone, implemented by the M5Unified microphone intrinsics. */
public final class NativeMicrophone implements Microphone {
    private static final NativeMicrophone INSTANCE = new NativeMicrophone();
    private static Microphone microphone = INSTANCE;

    private NativeMicrophone() {
    }

    /** The microphone the MCU facade hands out. */
    public static Microphone microphone() {
        return microphone;
    }

    /** Replaces the microphone for a whole-program emulator or unit test. */
    public static void setMicrophone(Microphone replacement) {
        microphone = replacement;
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
