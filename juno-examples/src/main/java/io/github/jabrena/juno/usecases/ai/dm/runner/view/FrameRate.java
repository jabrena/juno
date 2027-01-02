package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.time.Clock;

/**
 * Counts the frames a view renders and, once a second, works out how many it managed in that second. Only primitives,
 * so counting allocates nothing.
 *
 * @since 0.3.0
 */
final class FrameRate {
    private static final int WINDOW_MILLIS = 1000;

    private final Clock clock;
    private int windowStart;
    private int frames;
    private int perSecond;

    FrameRate(Clock clock) {
        this.clock = clock;
    }

    /** Starts a new window: a resumed or new run does not count the time spent in menus. */
    void restart() {
        windowStart = clock.millis();
        frames = 0;
    }

    /** Counts one frame; true when a window has just closed and {@link #perSecond()} has a new value. */
    boolean tick() {
        frames++;
        int elapsed = clock.millis() - windowStart;
        if (elapsed < WINDOW_MILLIS) {
            return false;
        }
        perSecond = frames * WINDOW_MILLIS / elapsed;
        restart();
        return true;
    }

    /** Frames per second over the last closed window, or 0 before the first one closes. */
    int perSecond() {
        return perSecond;
    }
}
