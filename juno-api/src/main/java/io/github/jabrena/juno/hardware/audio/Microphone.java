package io.github.jabrena.juno.hardware.audio;

/**
 * One onboard microphone, from {@link io.github.jabrena.juno.hardware.MCU#getMicrophones()}: index 0 is a board's only
 * microphone, or the left one of two, with the right one at index 1. Samples are written into caller-owned buffers. On
 * the Chain Captain, which has one, the microphone and the speaker share one codec: starting a capture stops the
 * speaker, and {@link Audio#play(short[], int, int)} or {@link Audio#tone(int, int)} stops the microphone. The CoreP4X's
 * two microphones follow the same rule, and can record at the same time as each other at one shared sample rate.
 *
 * @since 0.3.0
 */
public interface Microphone {
    /** Starts the microphone capture task. */
    boolean begin();

    /**
     * Stops the microphone capture task, ending a capture in progress early. The samples already written stay in the
     * caller's buffer; {@link #begin()} or {@link #record(short[], int, int)} starts the microphone again.
     */
    void end();

    /** Whether a previously submitted buffer is still being captured. */
    boolean isRecording();

    /**
     * Queues a mono PCM capture into {@code samples}. The buffer is owned by the caller and must remain available until
     * the capture completes. No Java object is allocated.
     *
     * @param samples caller-owned 16-bit sample buffer
     * @param sampleCount number of samples to write, at most {@code samples.length}
     * @param sampleRate capture rate in hertz
     * @return whether the capture was queued
     */
    boolean record(short[] samples, int sampleCount, int sampleRate);
}
