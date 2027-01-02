package io.github.jabrena.juno.util.mvc;

/**
 * A {@link View} driven by the board's push buttons, such as the two on a LILYGO T-Display-S3. A view that needs to
 * know whether a button is still held, to make a jump higher for example, asks that {@code Button} directly.
 *
 * @since 0.3.0
 */
public interface ButtonView extends View {
    /** The button at {@code button} in the router's array went down since the previous frame. */
    void pressed(int button);

    /** A button board has no touch panel, so a button view ignores touches. */
    @Override
    default void touch(int x, int y) {
        // No touch panel.
    }
}
