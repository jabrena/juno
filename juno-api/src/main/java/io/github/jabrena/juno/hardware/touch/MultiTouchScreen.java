package io.github.jabrena.juno.hardware.touch;

/**
 * A touch panel that reports several fingers at once, from {@link io.github.jabrena.juno.hardware.MCU#getTouchScreen()}.
 * {@link #readTouch()} samples every finger together; the inherited {@link #touchX()} and {@link #touchY()} are the first
 * finger's, so the panel also works wherever a {@link TouchScreen} is expected.
 *
 * @since 0.3.0
 */
public interface MultiTouchScreen extends TouchScreen {
    /** How many fingers the last {@link #readTouch()} found: 0 when the panel was not pressed. */
    int touchCount();

    /** The X coordinate of finger {@code index}, or -1 when the last {@link #readTouch()} found no such finger. */
    int touchX(int index);

    /** The Y coordinate of finger {@code index}, or -1 when the last {@link #readTouch()} found no such finger. */
    int touchY(int index);
}
