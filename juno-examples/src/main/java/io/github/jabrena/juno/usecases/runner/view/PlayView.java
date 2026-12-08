package io.github.jabrena.juno.usecases.runner.view;

import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.runner.model.RunnerModel;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * A run in progress. A press jumps, and the jump climbs for as long as a button stays down; each frame advances the
 * model and repaints what moved. A collision hands over to the game-over screen.
 */
public final class PlayView implements ButtonView {
    private final Navigator navigator;
    private final RunnerModel model;
    private final Palette palette;
    private final Button[] buttons;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final ObstacleSprites obstacles;
    private final Hud hud;
    private boolean jump;
    private int drawnScore;

    public PlayView(Navigator navigator, Display display, RunnerModel model, Palette palette, Button[] buttons) {
        this.navigator = navigator;
        this.model = model;
        this.palette = palette;
        this.buttons = buttons;
        this.scenery = new Scenery(display, model, palette);
        this.robot = new RobotSprite(display, model, palette);
        this.obstacles = new ObstacleSprites(display, model, palette);
        this.hud = new Hud(display, palette);
    }

    @Override
    public void enter() {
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
        Serial.println("Run started");
    }

    @Override
    public void pressed(int button) {
        jump = true;
    }

    @Override
    public void render() {
        model.step(jump, anyHeld());
        jump = false;
        obstacles.update();
        scenery.update();
        robot.draw();
        if (model.score() / 10 != drawnScore / 10) {
            drawnScore = model.score();
            hud.drawScore(drawnScore, model.best());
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
