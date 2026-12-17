package io.github.jabrena.juno.hardware.audio;

/**
 * The Chain Captain's onboard microphone. Samples are written into caller-owned buffers. The microphone and the speaker
 * share one codec: starting a capture stops the speaker, and {@link Audio#play(short[], int, int)} or
 * {@link Audio#tone(int, int)} stops the microphone.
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
