package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * Everything the views draw with, built once at startup and shared by every view. The panel has no frame buffer, so
 * each renderer remembers what it last put on the screen; one shared set means that memory is the screen's, whichever
 * view drew last, and the board holds a single copy of each renderer.
 *
 * @since 0.3.0
 */
public final class Stage {
    private final Display display;
    private final Palette palette;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final ObstacleSprites obstacles;
    private final Hud hud;

    public Stage(Display display, RunnerModel model) {
        this.display = display;
        this.palette = new Palette();
        this.scenery = new Scenery(display, model, palette);
        this.robot = new RobotSprite(display, model, palette);
        this.obstacles = new ObstacleSprites(display, model, palette);
        this.hud = new Hud(display, palette);
    }

    public Display display() {
        return display;
    }

    public Palette palette() {
        return palette;
    }

    public Scenery scenery() {
        return scenery;
    }

    public RobotSprite robot() {
        return robot;
    }

    public ObstacleSprites obstacles() {
        return obstacles;
    }

    public Hud hud() {
        return hud;
    }
}
