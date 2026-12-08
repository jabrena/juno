package io.github.jabrena.juno.usecases.runner.view;

/** The ids the screens are registered under: a view asks the navigator for another by id, never by reference. */
public final class RunnerViews {
    public static final int TITLE = 0;
    public static final int PLAY = 1;
    public static final int GAME_OVER = 2;
    public static final int SPLASH = 3;

    private RunnerViews() {
    }
}
