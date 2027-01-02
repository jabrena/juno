package io.github.jabrena.juno.util.mvc;

/**
 * Background work a {@link ViewRouter} advances a little every frame, before the active view renders: the
 * single-threaded alternative to a background thread, for a board whose RAM has no room for a thread stack.
 *
 * @since 0.1.0
 */
public interface Task {
    /** Does one short step of the work; does nothing once it is finished. */
    void step();
}
