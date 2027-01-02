package io.github.jabrena.juno.annotations;

/**
 * Selects the LILYGO T-Display-S3 as {@link Board @Board}'s target. Use
 * {@link io.github.jabrena.juno.hardware.MCU} to reach its built-in hardware: the 1.9" 320x170 display through
 * {@code MCU.getDisplay()} and its two buttons through {@code MCU.getButtons()}.
 *
 * @since 0.3.0
 */
public final class LilygoTDisplayS3Board implements BoardSupported {
    private LilygoTDisplayS3Board() {
    }
}
