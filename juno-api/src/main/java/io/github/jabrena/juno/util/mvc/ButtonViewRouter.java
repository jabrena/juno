package io.github.jabrena.juno.util.mvc;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * The controller of a program driven by push buttons, using {@link ButtonView} screens: the button counterpart of
 * {@link ViewRouter}. Each frame it asks every button whether it went down, so none keeps a stale press, and gives
 * each new press to the active view; then it advances the background {@link Task}, applies a pending switch and lets
 * the active view render. Built with {@code MCU.getButtons()}, it serves any board that has buttons.
 *
 * @since 0.3.0
 */
public final class ButtonViewRouter implements Navigator {
    /** How many views a program can register. */
    public static final int MAX_VIEWS = 8;

    private static final int NONE = -1;
    private static final int HISTORY_DEPTH = 4;

    private final ButtonView[] views = new ButtonView[MAX_VIEWS];
    private final int framePeriodMs;
    private final Button[] buttons;
    private final Clock clock;
    private final int[] history = new int[HISTORY_DEPTH];
    private int historySize;
    private int active = NONE;
    private int pending = NONE;
    private boolean pendingIsBack;
    private Task task = new Idle();

    /** A router reading {@code buttons} and rendering a frame every {@code framePeriodMs} of the board's clock. */
    public ButtonViewRouter(int framePeriodMs, Button[] buttons) {
        this(framePeriodMs, buttons, MCU.getClock());
    }

    /** A router using {@code clock}, which can be mocked in a unit test. */
    public ButtonViewRouter(int framePeriodMs, Button[] buttons, Clock clock) {
        this.framePeriodMs = framePeriodMs;
        this.buttons = buttons;
        this.clock = clock;
    }

    /** Registers {@code view} under {@code viewId}, so that {@link #show} can switch to it. */
    public void register(int viewId, ButtonView view) {
        views[viewId] = view;
    }

    /** Sets the work advanced a step every frame, before the active view renders. */
    public void background(Task work) {
        task = work;
    }

    /** Makes {@code viewId} the first active view and draws it, before {@link #run()} starts the loop. */
    public void start(int viewId) {
        active = viewId;
        views[active].enter();
    }

    @Override
    public void show(int viewId) {
        pending = viewId;
        pendingIsBack = false;
    }

    @Override
    public void back() {
        if (historySize > 0) {
            pending = history[historySize - 1];
            pendingIsBack = true;
        }
    }

    /**
     * Runs the frame loop; never returns. Frames start every {@code framePeriodMs}; a long stall restarts the schedule
     * rather than rushing to catch up.
     */
    @SuppressWarnings("java:S2189")
    public void run() {
        int next = clock.millis();
        while (true) {
            handleButtons();
            task.step();
            switchIfRequested();
            views[active].render();
            next = next + framePeriodMs;
            int wait = next - clock.millis();
            if (wait > 0) {
                Delay.millis(wait);
            } else if (wait < -4 * framePeriodMs) {
                next = clock.millis();
            }
        }
    }

    private void handleButtons() {
        for (int index = 0; index < buttons.length; index++) {
            if (buttons[index].wasPressed()) {
                views[active].pressed(index);
            }
        }
    }

    private void switchIfRequested() {
        if (pending == NONE) {
            return;
        }
        int next = pending;
        pending = NONE;
        if (next == active) {
            return;
        }
        if (pendingIsBack) {
            historySize = historySize - 1;
        } else {
            remember(active);
        }
        active = next;
        views[active].enter();
    }

    /** Pushes {@code viewId} on the back stack, dropping the oldest entry when it is full. */
    private void remember(int viewId) {
        if (historySize == HISTORY_DEPTH) {
            for (int index = 1; index < HISTORY_DEPTH; index++) {
                history[index - 1] = history[index];
            }
            historySize = historySize - 1;
        }
        history[historySize] = viewId;
        historySize = historySize + 1;
    }

    /** The background task of a program that has none. */
    private static final class Idle implements Task {
        @Override
        public void step() {
            // Nothing to advance.
        }
    }
}
