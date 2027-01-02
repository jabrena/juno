package io.github.jabrena.juno.hardware.audio;

/**
 * The built-in speaker of the M5Stack Cardputer and Chain Captain. Take it once at startup and reuse it; tone and sample
 * playback allocate no Java objects.
 *
 * @since 0.1.0
 */
public interface Audio {
    /** Sets the speaker master volume, clamped to the M5Stack range from {@code 0} (mute) to {@code 255} (maximum). */
    void setVolume(int volume);

    /** Stops the currently playing tone, if any. */
    void stop();

    /** Plays a tone at {@code frequencyHz} for {@code durationMillis}. */
    void tone(int frequencyHz, int durationMillis);

    /**
     * Starts playing mono 16-bit PCM from {@code samples}, replacing any sound in progress. The buffer is owned by the
     * caller and is read while it plays, so keep it unchanged until {@link #isPlaying()} returns {@code false}. On a
     * board whose microphone shares the speaker's codec (the Chain Captain), the microphone is stopped first.
     *
     * @param samples caller-owned 16-bit sample buffer
     * @param sampleCount number of samples to play, at most {@code samples.length}
     * @param sampleRate playback rate in hertz
     * @return whether playback started
     */
    boolean play(short[] samples, int sampleCount, int sampleRate);

    /** Whether a tone or a {@link #play(short[], int, int) sample buffer} is still playing. */
    boolean isPlaying();
}
