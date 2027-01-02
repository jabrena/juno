package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.ai.dm.runner.ai.MachinePlayer;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Hud;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.ObstacleSprites;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Palette;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.RobotSprite;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Scenery;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * A run in progress. A press jumps, and the jump climbs for as long as a button stays down: the player's buttons, or
 * the machine's answer when it plays. Each frame advances the model and repaints what moved. In a machine run BOOT
 * pauses it; coming back from the pause resumes the same run. A collision hands over to the game-over screen.
 *
 * @since 0.3.0
 */
public final class PlayView implements ButtonView {
    private final Navigator navigator;
    private final RunnerModel model;
    private final Palette palette;
    private final Button[] buttons;
    private final MachinePlayer machine;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final ObstacleSprites obstacles;
    private final Hud hud;
    private boolean jump;
    private boolean machinePressed;
    private final FrameRate frameRate;
    private int drawnScore;
    private int loggedFps;

    public PlayView(Navigator navigator, Stage stage, RunnerModel model, Button[] buttons, MachinePlayer machine,
            Clock clock) {
        this.navigator = navigator;
        this.model = model;
        this.palette = stage.palette();
        this.buttons = buttons;
        this.machine = machine;
        this.scenery = stage.scenery();
        this.robot = stage.robot();
        this.obstacles = stage.obstacles();
        this.hud = stage.hud();
        this.frameRate = new FrameRate(clock);
    }

    @Override
    public void enter() {
        if (model.isPaused()) {
            resume();
            return;
        }
        model.start();
        // The part of the day can change between runs, never during one: the screen is repainted only here.
        palette.use(model.period());
        scenery.drawAll();
        robot.reset();
        obstacles.reset();
        robot.draw();
        drawnScore = model.score();
        hud.drawScore(drawnScore, model.best());
        jump = false;
        machinePressed = false;
        if (model.isMachine()) {
            hud.showMachineTag();
        }
        hud.drawFps(frameRate.perSecond());
        frameRate.restart();
        Serial.println(model.isMachine() ? "Run started: machine" : "Run started: human");
    }

    @Override
    public void pressed(int button) {
        if (!model.isMachine()) {
            jump = true;
        } else if (button == RunnerViews.CONFIRM_BUTTON && model.isRunning()) {
            model.pause();
            Serial.println("Run paused");
            navigator.show(RunnerViews.PAUSE);
        }
    }

    /** Repaints the paused run as it stood, in the same colors, and carries on from that frame. */
    private void resume() {
        model.resume();
        scenery.drawAll();
        robot.reset();
        robot.draw();
        obstacles.reset();
        obstacles.update();
        drawnScore = model.score();
        hud.drawScore(drawnScore, model.best());
        if (model.isMachine()) {
            hud.showMachineTag();
        }
        hud.drawFps(frameRate.perSecond());
        frameRate.restart();
        Serial.println("Run resumed");
    }

    @Override
    public void render() {
        if (model.isPaused()) {
            // The press that paused is handled before this frame renders; the pause screen takes over next frame.
            return;
        }
        if (model.isMachine()) {
            // The machine holds the button as the model answers; a new hold is a jump, as for a person.
            boolean press = machine.presses(model);
            model.step(press && !machinePressed, press);
            machinePressed = press;
        } else {
            model.step(jump, anyHeld());
        }
        jump = false;
        obstacles.update();
        scenery.update();
        robot.draw();
        if (model.score() / 10 != drawnScore / 10) {
            drawnScore = model.score();
            hud.drawScore(drawnScore, model.best());
            if (model.isMachine()) {
                hud.showMachineTag();
            }
        }
        if (frameRate.tick()) {
            int fps = frameRate.perSecond();
            hud.drawFps(fps);
            // The reading flickers by a frame either side of the target; only a real change reaches the log.
            if (fps > loggedFps + 2 || fps < loggedFps - 2) {
                loggedFps = fps;
                Serial.print("FPS: ");
                Serial.println(fps);
            }
        }
        if (!model.isRunning()) {
            navigator.show(RunnerViews.GAME_OVER);
        }
    }

    private boolean anyHeld() {
        for (Button button : buttons) {
            if (button.isPressed()) {
                return true;
            }
        }
        return false;
    }
}
