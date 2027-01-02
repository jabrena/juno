package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.display.Display;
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
 * The startup screen while the local time is looked up: a time-lapse that paints the morning, the afternoon, the
 * evening and the night for a second and a half each, named under the game's name, with the robot running, the clouds
 * drifting and the lookup's progress in the corner. Once the lookup has ended and a whole day has played, venetian blinds close over the screen in
 * the sky color of the real part of the day, and the title scene, painted in that same sky, opens from behind them.
 * The title plays it again when left idle; then a press skips straight to the blinds.
 *
 * @since 0.3.0
 */
public final class SplashView implements ButtonView {
    private static final int FRAMES_PER_PERIOD = 60;
    private static final int[] CYCLE = {DayPeriod.MORNING, DayPeriod.AFTERNOON, DayPeriod.EVENING, DayPeriod.NIGHT};
    private static final int MIN_FRAMES = FRAMES_PER_PERIOD * 4;
    private static final int FRAMES_PER_DOT = 10;
    private static final int SCROLL_SPEED = 2;
    private static final int BLINDS = 10;
    private static final int BLIND_FRAMES = 16;

    private final Navigator navigator;
    private final Display display;
    private final RunnerModel model;
    private final Palette palette;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final Hud hud;
    private int frames;
    private int cycle;
    /** Frames into the closing blinds, or -1 while the day plays. */
    private int blindFrame;
    private int blindHeight;

    public SplashView(Navigator navigator, Stage stage, RunnerModel model) {
        this.navigator = navigator;
        this.display = stage.display();
        this.model = model;
        this.palette = stage.palette();
        this.scenery = stage.scenery();
        this.robot = stage.robot();
        this.hud = stage.hud();
    }

    @Override
    public void enter() {
        frames = 0;
        cycle = 0;
        blindFrame = -1;
        model.reset();
        repaint();
    }

    @Override
    public void render() {
        if (blindFrame >= 0) {
            closeBlinds();
            return;
        }
        frames++;
        if (frames % FRAMES_PER_PERIOD == 0) {
            // A phase ends: after the night of a whole day, and once the time is known, the blinds close.
            if (model.isTimeLookupDone() && frames >= MIN_FRAMES) {
                startBlinds();
                return;
            }
            cycle = (cycle + 1) % CYCLE.length;
            repaint();
        } else {
            model.backdrop().scroll(SCROLL_SPEED);
            model.robot().move(false);
            scenery.update();
            robot.draw();
            if (frames % FRAMES_PER_DOT == 0) {
                hud.drawStatus(model.timeStatus(), dots());
            }
        }
    }

    private void startBlinds() {
        palette.use(model.period());
        blindFrame = 0;
        blindHeight = 0;
    }

    /** Grows every blind a little toward the next one; the title takes over once they meet. */
    private void closeBlinds() {
        blindFrame++;
        int pitch = (display.height() + BLINDS - 1) / BLINDS;
        int height = pitch * blindFrame / BLIND_FRAMES;
        for (int blind = 0; blind < BLINDS; blind++) {
            display.fillRect(0, blind * pitch + blindHeight, display.width(), height - blindHeight, palette.sky());
        }
        blindHeight = height;
        if (blindFrame == BLIND_FRAMES) {
            navigator.show(RunnerViews.TITLE);
        }
    }

    @Override
    public void pressed(int button) {
        // Once the lookup has ended, a press skips the rest of the day: the blinds close and the title opens. While
        // it still runs, presses wait, since the title needs to know the part of the day.
        if (model.isTimeLookupDone() && blindFrame < 0) {
            startBlinds();
        }
    }

    /** Paints the whole screen in the next part of the day. */
    private void repaint() {
        palette.use(CYCLE[cycle]);
        scenery.drawAll();
        robot.reset();
        robot.draw();
        hud.showSplash(DayPeriod.name(CYCLE[cycle]));
        hud.drawStatus(model.timeStatus(), dots());
    }

    /** Zero to three dots, one more every few frames while the lookup runs; none once it has ended. */
    private int dots() {
        return model.isTimeLookupDone() ? 0 : (frames / FRAMES_PER_DOT) % 4;
    }
}
