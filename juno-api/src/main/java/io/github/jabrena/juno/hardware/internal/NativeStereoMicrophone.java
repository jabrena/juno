package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.audio.Microphone;

/**
 * One of the CoreP4X's two microphones. Both feed one codec, so the runtime captures them together and hands each
 * microphone its own channel: they can record at the same time, into two buffers, at one shared sample rate.
 *
 * @since 0.3.0
 */
public final class NativeStereoMicrophone implements Microphone {
    /** What {@link io.github.jabrena.juno.hardware.MCU#getMicrophones()} returns: the left one, then the right one. */
    private static Microphone[] microphones = {new NativeStereoMicrophone(0), new NativeStereoMicrophone(1)};

    private final int channel;

    private NativeStereoMicrophone(int channel) {
        this.channel = channel;
    }

    /** The microphones the MCU facade hands out. */
    public static Microphone[] microphones() {
        return microphones;
    }

    /** Replaces the microphones for a whole-program emulator in a test, never on the board. */
    public static void setMicrophones(Microphone[] replacement) {
        microphones = replacement;
    }

    @Override
    public boolean begin() {
        return beginChannel(channel);
    }

    @Override
    public void end() {
        endChannel(channel);
    }

    @Override
    public boolean isRecording() {
        return isChannelRecording(channel);
    }

    @Override
    public boolean record(short[] samples, int sampleCount, int sampleRate) {
        return recordChannel(channel, samples, sampleCount, sampleRate);
    }

    private static native boolean beginChannel(int channel);

    private static native void endChannel(int channel);

    private static native boolean isChannelRecording(int channel);

    private static native boolean recordChannel(int channel, short[] samples, int sampleCount, int sampleRate);
}
