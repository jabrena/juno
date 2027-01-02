package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.DayPeriod;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Hud;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Palette;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.RobotSprite;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Scenery;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The title screen: the scenery standing still in the colors of the local part of the day, the robot, and the game's
 * name. Any button goes on to choose who plays. Left alone for 15 seconds, it plays the splash's day again: the four
 * parts of the day, then the blinds back to this screen.
 *
 * @since 0.3.0
 */
public final class TitleView implements ButtonView {
    /** 15 s at 25 ms a frame. */
    private static final int IDLE_FRAMES = 600;

    private final Navigator navigator;
    private final RunnerModel model;
    private final Palette palette;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final Hud hud;
    private int idleFrames;

    public TitleView(Navigator navigator, Stage stage, RunnerModel model) {
        this.navigator = navigator;
        this.model = model;
        this.palette = stage.palette();
        this.scenery = stage.scenery();
        this.robot = stage.robot();
        this.hud = stage.hud();
    }

    @Override
    public void enter() {
        idleFrames = 0;
        model.reset();
        palette.use(model.period());
        scenery.drawAll();
        robot.reset();
        robot.draw();
        hud.showTitle(DayPeriod.name(model.period()));
    }

    @Override
    public void render() {
        // A still screen until a button is pressed, or until it has been idle long enough to replay the day.
        idleFrames++;
        if (idleFrames == IDLE_FRAMES) {
            Serial.println("Title idle: replaying the day");
            navigator.show(RunnerViews.SPLASH);
        }
    }

    @Override
    public void pressed(int button) {
        navigator.show(RunnerViews.MODE);
    }
}
