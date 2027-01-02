package io.github.jabrena.juno.usecases.ai.dm.runner.view;

/**
 * The ids the screens are registered under: a view asks the navigator for another by id, never by reference.
 *
 * @since 0.3.0
 */
public final class RunnerViews {
    public static final int TITLE = 0;
    public static final int PLAY = 1;
    public static final int GAME_OVER = 2;
    public static final int SPLASH = 3;
    public static final int MODE = 4;
    public static final int PAUSE = 5;
    /** In the menus, KEY (the second of {@code MCU.getButtons()}) moves the choice... */
    public static final int SELECT_BUTTON = 1;
    /** ...and BOOT (the first) confirms it; in a machine run BOOT also pauses. */
    public static final int CONFIRM_BUTTON = 0;

    private RunnerViews() {
    }
}
