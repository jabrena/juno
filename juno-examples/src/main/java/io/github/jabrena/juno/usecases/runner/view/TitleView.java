package io.github.jabrena.juno.usecases.runner.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.runner.model.DayPeriod;
import io.github.jabrena.juno.usecases.runner.model.RunnerModel;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The title screen: the scenery standing still in the colors of the local part of the day, the robot, and the game's
 * name. Any button starts a run.
 */
public final class TitleView implements ButtonView {
    private final Navigator navigator;
    private final RunnerModel model;
    private final Palette palette;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final Hud hud;

    public TitleView(Navigator navigator, Display display, RunnerModel model, Palette palette) {
        this.navigator = navigator;
        this.model = model;
        this.palette = palette;
        this.scenery = new Scenery(display, model, palette);
        this.robot = new RobotSprite(display, model, palette);
        this.hud = new Hud(display, palette);
    }

    @Override
    public void enter() {
        model.reset();
        palette.use(model.period());
        scenery.drawAll();
        robot.reset();
        robot.draw();
        hud.showTitle(DayPeriod.name(model.period()));
    }

    @Override
    public void render() {
        // A still screen: nothing changes until a button is pressed.
    }

    @Override
    public void pressed(int button) {
        navigator.show(RunnerViews.PLAY);
    }
}
