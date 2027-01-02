package io.github.jabrena.juno.hardware.button;

/**
 * One push button on the board, polled by the program. {@link #isPressed()} answers whether it is held down now;
 * {@link #wasPressed()} answers whether it went down since that method last asked, so a program reacts once per press
 * however long the button is held.
 *
 * @since 0.3.0
 */
public interface Button {

    /** Whether the button is held down now. */
    boolean isPressed();

    /**
     * Whether the button went down since the previous call: {@code true} once per press, then {@code false} until it is
     * released and pressed again. Call it at least once per loop iteration so no press is missed.
     */
    boolean wasPressed();
}
