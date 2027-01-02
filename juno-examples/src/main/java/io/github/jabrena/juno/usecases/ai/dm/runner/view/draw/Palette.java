package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.DayPeriod;

/**
 * The colors of the scenery, the robot and the text for one part of the day: a pale morning, a bright afternoon, a sunset
 * evening, and a night with a moon in place of the sun. Every renderer reads the same instance, so a screen switches
 * the whole picture with one {@link #use(int)} before it paints.
 *
 * @since 0.3.0
 */
public final class Palette {
    /** Per period, in {@link DayPeriod} order: morning, afternoon, evening, night. */
    private static final int[] SKY = {
        Display.color(135, 190, 235), Display.color(70, 150, 230), Display.color(200, 90, 80), Display.color(24, 28, 64)
    };
    private static final int[] SUN = {
        Display.color(255, 225, 130), Display.color(255, 235, 80), Display.color(255, 170, 60), Display.color(230, 230, 200)
    };
    private static final int[] SAND = {
        Display.color(210, 170, 110), Display.color(220, 175, 100), Display.color(170, 110, 70), Display.color(110, 85, 60)
    };
    private static final int[] GROUND_LINE = {
        Display.color(245, 215, 150), Display.color(250, 220, 140), Display.color(220, 150, 90), Display.color(150, 120, 80)
    };
    private static final int[] PEBBLE = {
        Display.color(140, 100, 60), Display.color(130, 90, 50), Display.color(100, 60, 40), Display.color(70, 50, 35)
    };
    private static final int[] NEAR_CLOUD = {
        Display.color(255, 255, 255), Display.color(250, 250, 250), Display.color(250, 180, 150), Display.color(90, 95, 130)
    };
    private static final int[] NEAR_SHADE = {
        Display.color(200, 210, 230), Display.color(190, 200, 220), Display.color(200, 120, 120), Display.color(70, 75, 110)
    };
    private static final int[] FAR_CLOUD = {
        Display.color(215, 230, 245), Display.color(170, 200, 235), Display.color(220, 140, 120), Display.color(60, 65, 105)
    };
    private static final int[] FAR_SHADE = {
        Display.color(185, 205, 230), Display.color(140, 175, 220), Display.color(180, 100, 100), Display.color(50, 55, 95)
    };
    private static final int[] TEXT = {
        Display.color(20, 30, 60), Display.color(10, 20, 50), Display.color(255, 240, 210), Display.color(250, 240, 210)
    };
    /**
     * The robot's body and metal: a mid royal blue with bright silver against the light daytime skies, light cyan with
     * steel against the dark ones.
     */
    private static final int[] ROBOT_BODY = {
        Display.color(50, 110, 210), Display.color(50, 110, 210), Display.color(90, 200, 230), Display.color(90, 200, 230)
    };
    private static final int[] ROBOT_METAL = {
        Display.color(215, 220, 230), Display.color(215, 220, 230), Display.color(60, 120, 150), Display.color(60, 120, 150)
    };
    private static final int[] ACCENT = {
        Display.color(200, 80, 30), Display.color(180, 40, 20), Display.color(255, 220, 90), Display.color(250, 190, 70)
    };

    private int period = DayPeriod.NIGHT;

    /** Switches to the colors of {@code period}, one of the {@link DayPeriod} constants. */
    public void use(int period) {
        this.period = period;
    }

    public int sky() {
        return SKY[period];
    }

    /** The sun, or the moon at night. */
    int sun() {
        return SUN[period];
    }

    int sand() {
        return SAND[period];
    }

    int groundLine() {
        return GROUND_LINE[period];
    }

    int pebble() {
        return PEBBLE[period];
    }

    int nearCloud() {
        return NEAR_CLOUD[period];
    }

    int nearShade() {
        return NEAR_SHADE[period];
    }

    int farCloud() {
        return FAR_CLOUD[period];
    }

    int farShade() {
        return FAR_SHADE[period];
    }

    int robotBody() {
        return ROBOT_BODY[period];
    }

    int robotMetal() {
        return ROBOT_METAL[period];
    }

    int text() {
        return TEXT[period];
    }

    int accent() {
        return ACCENT[period];
    }
}
