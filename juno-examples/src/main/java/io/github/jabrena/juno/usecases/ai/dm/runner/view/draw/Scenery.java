package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Backdrop;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Robot;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * Draws the sky, the sun (the moon at night), the clouds, the desert floor and its pebbles from the model's {@link Backdrop}. A moving
 * cloud only repaints itself and clears the strip it left behind: with the sun where that strip crosses it, and never
 * over the robot, so the cloud passes behind both.
 *
 * @since 0.3.0
 */
public final class Scenery {
    private static final int PEBBLE_Y = RunnerModel.GROUND_Y + 10;
    private static final int SUN_RADIUS = 14;
    private static final int SUN_Y = 34;
    /** A near cloud's horizontal bands, top to bottom; their rows do not overlap. The last band is the shade. */
    private static final int[] BAND_X = {12, 6, 0, 4};
    private static final int[] BAND_Y = {0, 4, 8, 13};
    private static final int[] BAND_WIDTH = {14, 28, 42, 34};
    private static final int[] BAND_HEIGHT = {4, 4, 5, 3};
    private static final int NOT_DRAWN = Integer.MIN_VALUE;

    private final Display display;
    private final Palette palette;
    private final Backdrop backdrop;
    private final Robot robot;
    private final int sunX;
    private final int[] drawnCloudX = new int[Backdrop.CLOUDS];
    private final int[] drawnPebbleX = new int[Backdrop.PEBBLES];
    /** The robot's sprite this frame: the box the clouds leave alone. */
    private int robotTop;
    private int robotBottom;

    public Scenery(Display display, RunnerModel model, Palette palette) {
        this.display = display;
        this.palette = palette;
        this.backdrop = model.backdrop();
        this.robot = model.robot();
        this.sunX = display.width() - 40;
    }

    /** Paints the whole background from the model, as a screen does when it is entered. */
    public void drawAll() {
        robotTop = 0;
        robotBottom = 0;
        display.fillRect(0, 0, display.width(), RunnerModel.GROUND_Y, palette.sky());
        display.fillRect(0, RunnerModel.GROUND_Y, display.width(), display.height() - RunnerModel.GROUND_Y,
                palette.sand());
        display.fillRect(0, RunnerModel.GROUND_Y, display.width(), 2, palette.groundLine());
        display.fillCircle(sunX, SUN_Y, SUN_RADIUS, palette.sun());
        for (int i = 0; i < Backdrop.CLOUDS; i++) {
            drawnCloudX[i] = NOT_DRAWN;
            drawCloud(i);
        }
        for (int i = 0; i < Backdrop.PEBBLES; i++) {
            drawnPebbleX[i] = backdrop.pebbleX(i);
            drawPebble(i, drawnPebbleX[i], palette.pebble());
        }
    }

    /** Repaints the clouds and pebbles that moved since the last frame. */
    public void update() {
        robotTop = robot.spriteTop();
        robotBottom = robot.bottom();
        for (int i = 0; i < Backdrop.CLOUDS; i++) {
            int x = backdrop.cloudX(i);
            // A cloud that wrapped round is gone from the model before its last columns at the left edge were
            // cleared: clear where it was last drawn.
            if (drawnCloudX[i] != NOT_DRAWN && x > drawnCloudX[i]) {
                paintCloud(i, drawnCloudX[i], true);
                drawnCloudX[i] = NOT_DRAWN;
            }
            // A cloud that did not move is repainted only under the robot, to mend the strip the robot cleared.
            if (x != drawnCloudX[i] || (x < Robot.X + Robot.WIDTH && x + backdrop.cloudWidth(i) > Robot.X)) {
                drawCloud(i);
            }
        }
        for (int i = 0; i < Backdrop.PEBBLES; i++) {
            drawPebble(i, drawnPebbleX[i], palette.sand());
            drawnPebbleX[i] = backdrop.pebbleX(i);
            drawPebble(i, drawnPebbleX[i], palette.pebble());
        }
    }

    /** Clears the strip each band left behind since the last draw, then paints the bands at the cloud's position. */
    private void drawCloud(int i) {
        int scale = backdrop.cloudScale(i);
        int x = backdrop.cloudX(i);
        int moved = drawnCloudX[i] == NOT_DRAWN ? 0 : drawnCloudX[i] - x;
        if (moved > 0) {
            for (int band = 0; band < BAND_X.length; band++) {
                int right = x + (BAND_X[band] + BAND_WIDTH[band]) * scale / 2;
                fillAroundRobot(right, bandY(i, band), moved, BAND_HEIGHT[band] * scale / 2, palette.sky());
            }
        }
        paintCloud(i, x, false);
        drawnCloudX[i] = x;
    }

    /** Paints cloud {@code i}'s bands at {@code x}, or clears them to the sky. */
    private void paintCloud(int i, int x, boolean clear) {
        int scale = backdrop.cloudScale(i);
        for (int band = 0; band < BAND_X.length; band++) {
            boolean shade = band == BAND_X.length - 1;
            int color = clear
                    ? palette.sky()
                    : scale == 2
                            ? (shade ? palette.nearShade() : palette.nearCloud())
                            : (shade ? palette.farShade() : palette.farCloud());
            fillAroundRobot(x + BAND_X[band] * scale / 2, bandY(i, band), BAND_WIDTH[band] * scale / 2,
                    BAND_HEIGHT[band] * scale / 2, color);
        }
    }

    private int bandY(int cloud, int band) {
        return backdrop.cloudY(cloud) + BAND_Y[band] * backdrop.cloudScale(cloud) / 2;
    }

    /** Fills a rectangle except where it covers the robot's sprite, splitting it into up to four pieces around it. */
    private void fillAroundRobot(int x, int y, int width, int height, int color) {
        int clearLeft = Robot.X;
        int clearRight = Robot.X + Robot.WIDTH;
        int right = x + width;
        int bottom = y + height;
        if (right <= clearLeft || x >= clearRight || bottom <= robotTop || y >= robotBottom) {
            fill(x, y, width, height, color);
            return;
        }
        if (y < robotTop) {
            fill(x, y, width, robotTop - y, color);
        }
        if (bottom > robotBottom) {
            fill(x, robotBottom, width, bottom - robotBottom, color);
        }
        int top = y > robotTop ? y : robotTop;
        int low = bottom < robotBottom ? bottom : robotBottom;
        if (x < clearLeft) {
            fill(x, top, clearLeft - x, low - top, color);
        }
        if (right > clearRight) {
            fill(clearRight, top, right - clearRight, low - top, color);
        }
    }

    /** Fills a rectangle; clearing sky that crosses the sun goes pixel by pixel so the sun shows through again. */
    private void fill(int x, int y, int width, int height, int color) {
        int sky = palette.sky();
        boolean crossesSun = color == sky && x < sunX + SUN_RADIUS + 1 && x + width > sunX - SUN_RADIUS
                && y < SUN_Y + SUN_RADIUS + 1 && y + height > SUN_Y - SUN_RADIUS;
        if (!crossesSun) {
            display.fillRect(x, y, width, height, color);
            return;
        }
        for (int row = y; row < y + height; row++) {
            for (int column = x; column < x + width; column++) {
                int dx = column - sunX;
                int dy = row - SUN_Y;
                display.drawPixel(column, row, dx * dx + dy * dy <= SUN_RADIUS * SUN_RADIUS ? palette.sun() : sky);
            }
        }
    }

    private void drawPebble(int index, int x, int color) {
        int row = index % 3;
        display.fillRect(x, PEBBLE_Y + row * 6, 4 + row, 2, color);
    }
}
