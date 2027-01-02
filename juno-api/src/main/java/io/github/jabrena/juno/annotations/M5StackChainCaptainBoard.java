package io.github.jabrena.juno.annotations;

/**
 * Selects the M5Stack Chain Captain as {@link Board @Board}'s target.
 *
 * <p>Viewed from the front, with the display facing you, the three GPIO buttons are arranged as follows:
 *
 * <pre>
 *                         ┌─────────┐
 *                         │   OK    │  buttons[1]
 *                         └─────────┘
 *                         ┌─────────┐
 *                         │  NEXT   │  buttons[2]
 *                         └─────────┘
 *   ┌─────────┐
 *   │  PREV   │  buttons[0]
 *   └─────────┘
 *
 * </pre>
 *
 * <p>{@code PREV} is the lower-left button, {@code OK} is the upper-right button, and {@code NEXT} is the
 * lower-right button. {@code MCU.getButtons()} returns them in the order {@code PREV}, {@code OK}, {@code NEXT}; the
 * side power key is reserved for the board's native power and download-mode behavior.
 *
 * @since 0.3.0
 */
public final class M5StackChainCaptainBoard implements BoardSupported {
    private M5StackChainCaptainBoard() {
    }
}
