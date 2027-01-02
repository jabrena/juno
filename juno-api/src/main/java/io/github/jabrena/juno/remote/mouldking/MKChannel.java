package io.github.jabrena.juno.remote.mouldking;

/**
 * A Mould King 4.0 module's channel, the device slot it answers as: {@code CHANNEL_1} after power-on, and each press
 * of its button moves it on to {@code CHANNEL_2}, {@code CHANNEL_3}, then back to {@code CHANNEL_1}. One telegram
 * drives all three, so one board drives up to three modules at once.
 *
 * @since 0.3.0
 */
public enum MKChannel {
    /** The module as Device 1: its state after power-on. */
    CHANNEL_1(0),
    /** The module as Device 2: one press of its button. */
    CHANNEL_2(1),
    /** The module as Device 3: two presses of its button. */
    CHANNEL_3(2);

    private final int value;

    MKChannel(int value) {
        this.value = value;
    }

    /** The channel's index in the telegram's three device slots. */
    int value() {
        return value;
    }
}
