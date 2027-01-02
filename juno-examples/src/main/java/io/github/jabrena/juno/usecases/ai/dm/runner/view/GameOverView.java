package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Hud;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.RobotSprite;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The end of a run, drawn over the frozen last frame: the robot's red visor, the final score and the banner. Presses
 * are ignored for a moment, so the one that crashed does not restart at once; then any button goes back to choose
 * who plays the next run.
 *
 * @since 0.3.0
 */
public final class GameOverView implements ButtonView {
    /** 600 ms at 25 ms a frame. */
    private static final int PAUSE_FRAMES = 24;

    private final Navigator navigator;
    private final RunnerModel model;
    private final RobotSprite robot;
    private final Hud hud;
    private int frames;

    public GameOverView(Navigator navigator, Stage stage, RunnerModel model) {
        this.navigator = navigator;
        this.model = model;
        this.robot = stage.robot();
        this.hud = stage.hud();
    }

    @Override
    public void enter() {
        frames = 0;
        robot.drawCrashed();
        hud.drawScore(model.score(), model.best());
        hud.showGameOver();
        Serial.print("Game over, score ");
        Serial.print(model.score());
        Serial.print(", best ");
        Serial.println(model.best());
    }

    @Override
    public void render() {
        if (frames < PAUSE_FRAMES) {
            frames++;
        }
    }

    @Override
    public void pressed(int button) {
        if (frames >= PAUSE_FRAMES) {
            navigator.show(RunnerViews.MODE);
        }
    }
}
