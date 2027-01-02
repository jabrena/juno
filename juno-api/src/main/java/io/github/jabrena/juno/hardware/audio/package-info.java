/**
 * The board's audio devices. {@link io.github.jabrena.juno.hardware.audio.Audio} plays tones on M5Stack speakers and
 * {@link io.github.jabrena.juno.hardware.audio.Microphone} captures into caller-owned buffers; take devices once at
 * startup and reuse them, because board audio operations allocate no Java objects.
 *
 * @since 0.1.0
 */
@org.jspecify.annotations.NullMarked
package io.github.jabrena.juno.hardware.audio;
