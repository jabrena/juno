package io.github.jabrena.juno.hardware.internal;

/**
 * The link to the CoreP4X's Stamp-AddOn C6, behind {@code StampAddOnC6}.
 *
 * @since 0.3.0
 */
public final class NativeStampAddOnC6 {
    private NativeStampAddOnC6() {
    }

    /** Starts the add-on unless it is already running, and returns whether it answered. */
    public static native boolean begin();
}
