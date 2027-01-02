package io.github.jabrena.juno.remote.mouldking;

/**
 * An output of a Mould King 4.0 module, as printed on it: {@code A} to {@code D}.
 *
 * @since 0.3.0
 */
public enum MKPort {
    /** Output A. */
    A(0),
    /** Output B. */
    B(1),
    /** Output C. */
    C(2),
    /** Output D. */
    D(3);

    private final int value;

    MKPort(int value) {
        this.value = value;
    }

    /** The output's index in its module's four nibbles. */
    int value() {
        return value;
    }
}
