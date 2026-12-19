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
 *   Side power key: buttons[3]
 * </pre>
 *
 * <p>{@code PREV} is the lower-left button, {@code OK} is the upper-right button, and {@code NEXT} is the
 * lower-right button. {@code MCU.getButtons()} returns them in the order {@code PREV}, {@code OK}, {@code NEXT},
 * {@code POWER}.
 */
public final class M5StackChainCaptainBoard implements BoardSupported {
    private M5StackChainCaptainBoard() {
    }
}
