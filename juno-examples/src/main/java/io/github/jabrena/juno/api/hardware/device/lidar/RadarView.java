package io.github.jabrena.juno.api.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.lidar.RplidarA2;
import io.github.jabrena.juno.hardware.device.tft.Mhs35TftDisplay;
import io.github.jabrena.juno.hardware.display.Display;

/**
 * A polar radar view of one lidar revolution on a 480x320 MHS-3.5 display: range rings labelled in millimetres, a
 * spoke every 30 degrees labelled in degrees (0 at the top, clockwise, as the lidar counts them), one red dot per
 * degree that had a return, and a header with the revolution rate and the nearest obstacle.
 *
 * <p>The screen is never cleared between revolutions: each one erases only the dots the previous one drew, then draws
 * its own, so the picture does not flicker. The grid is repainted every {@link #GRID_EVERY} revolutions to close the
 * small gaps erased dots leave in it. Tapping the screen ({@link #nextRange()}) cycles the range through
 * {@link #RANGES_MM}, or the ranges given to the constructor.
 *
 * <p>Allocation: the constructor allocates the sine table and the two coordinate tables; drawing allocates nothing.
 *
 * @since 0.3.0
 */
final class RadarView {
    /** The ranges a tap cycles through, in millimetres: the outer ring's distance. */
    static final int[] RANGES_MM = {1000, 2000, 4000, 8000};
    /** Revolutions between grid repaints. */
    static final int GRID_EVERY = 25;

    private static final int CENTER_X = 240;
    private static final int CENTER_Y = 172;
    private static final int RADIUS = 132;
    private static final int RINGS = 4;
    private static final int SPOKE_DEGREES = 30;
    private static final int DOT = 2;
    private static final int FIXED_ONE = 1024;
    private static final int GRID = Display.color(70, 70, 70);
    private static final int LABEL = Display.color(150, 150, 150);
    private static final int DOT_COLOR = Display.RED;
    private static final int HEADER = Display.WHITE;
    private static final int NEAREST = Display.color(255, 80, 80);
    private static final int NONE = -1;

    private final Mhs35TftDisplay tft;
    /** The ranges a tap cycles through, in millimetres. */
    private final int[] ranges;
    /** sin(degree) * 1024, for degree 0..359; cosine is the entry 90 degrees on. */
    private final int[] sine = new int[RplidarA2.DEGREES];
    private final int[] dotX = new int[RplidarA2.DEGREES];
    private final int[] dotY = new int[RplidarA2.DEGREES];
    private int rangeIndex = 1;

    RadarView(Mhs35TftDisplay tft) {
        this(tft, RANGES_MM);
    }

    /** A view whose taps cycle through {@code ranges}, in millimetres, starting at the second. */
    RadarView(Mhs35TftDisplay tft, int[] ranges) {
        this.tft = tft;
        this.ranges = ranges;
        for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
            sine[degree] = (int) Math.round(Math.sin(degree * Math.PI / 180.0) * FIXED_ONE);
            dotX[degree] = NONE;
        }
    }

    /** Clears the screen and draws the empty grid for the current range. */
    void redraw() {
        tft.fillScreen(Display.BLACK);
        forgetDots();
        drawGrid();
        drawRangeLabel();
    }

    /** Switches to the next range and redraws. */
    void nextRange() {
        rangeIndex = (rangeIndex + 1) % ranges.length;
        redraw();
    }

    /** The outer ring's distance, in millimetres. */
    int rangeMillimetres() {
        return ranges[rangeIndex];
    }

    /**
     * Shows one revolution: 360 distances in millimetres, 0 where no return came back. {@code rateTenths} is the
     * revolution rate in tenths of a hertz.
     */
    void show(int[] scan, int revolution, int rateTenths) {
        int range = ranges[rangeIndex];
        int nearest = 0;
        int nearestDegree = 0;
        int points = 0;
        for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
            if (dotX[degree] != NONE) {
                tft.fillRect(dotX[degree], dotY[degree], DOT, DOT, Display.BLACK);
                dotX[degree] = NONE;
            }
            int distance = scan[degree];
            if (distance <= 0) {
                continue;
            }
            points++;
            if (nearest == 0 || distance < nearest) {
                nearest = distance;
                nearestDegree = degree;
            }
            if (distance <= range) {
                int radius = distance * RADIUS / range;
                int x = CENTER_X + radius * sine[degree] / FIXED_ONE;
                int y = CENTER_Y - radius * cosine(degree) / FIXED_ONE;
                tft.fillRect(x, y, DOT, DOT, DOT_COLOR);
                dotX[degree] = x;
                dotY[degree] = y;
            }
        }
        if (revolution % GRID_EVERY == 0) {
            drawGrid();
        }
        drawHeader(revolution, rateTenths, points, nearest, nearestDegree);
    }

    private int cosine(int degree) {
        return sine[(degree + 90) % RplidarA2.DEGREES];
    }

    private void forgetDots() {
        for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
            dotX[degree] = NONE;
        }
    }

    /** Rings, spokes, their labels and the lidar itself at the center. */
    private void drawGrid() {
        int range = ranges[rangeIndex];
        tft.setTextSize(1);
        tft.setTextColor(LABEL, Display.BLACK);
        for (int ring = 1; ring <= RINGS; ring++) {
            int radius = RADIUS * ring / RINGS;
            tft.drawCircle(CENTER_X, CENTER_Y, radius, GRID);
            tft.setCursor(CENTER_X + 3, CENTER_Y - radius - Mhs35TftDisplay.CHAR_HEIGHT - 1);
            tft.print(range * ring / RINGS);
        }
        for (int degree = 0; degree < RplidarA2.DEGREES; degree += SPOKE_DEGREES) {
            int x = CENTER_X + RADIUS * sine[degree] / FIXED_ONE;
            int y = CENTER_Y - RADIUS * cosine(degree) / FIXED_ONE;
            drawLine(CENTER_X, CENTER_Y, x, y, GRID);
            int labelRadius = RADIUS + 11;
            int labelX = CENTER_X + labelRadius * sine[degree] / FIXED_ONE;
            int labelY = CENTER_Y - labelRadius * cosine(degree) / FIXED_ONE;
            int digits = degree < 10 ? 1 : degree < 100 ? 2 : 3;
            tft.setCursor(labelX - digits * Mhs35TftDisplay.CHAR_WIDTH / 2, labelY - Mhs35TftDisplay.CHAR_HEIGHT / 2);
            tft.print(degree);
        }
        tft.fillCircle(CENTER_X, CENTER_Y, 3, Display.GREEN);
    }

    private void drawRangeLabel() {
        tft.setTextSize(1);
        tft.setTextColor(HEADER, Display.BLACK);
        tft.setCursor(392, 4);
        tft.print("range ");
        tft.print(ranges[rangeIndex] / 1000);
        tft.print(" m ");
        tft.setTextColor(LABEL, Display.BLACK);
        tft.setCursor(392, 14);
        tft.print("tap to zoom");
    }

    private void drawHeader(int revolution, int rateTenths, int points, int nearest, int nearestDegree) {
        tft.setTextSize(1);
        tft.setTextColor(HEADER, Display.BLACK);
        tft.setCursor(4, 4);
        tft.print(rateTenths / 10);
        tft.print(".");
        tft.print(rateTenths % 10);
        tft.print(" Hz (");
        tft.print(rateTenths * 6);
        tft.print(" RPM)  rev ");
        tft.print(revolution);
        tft.print("  points ");
        tft.print(points);
        tft.print("   ");
        tft.setTextColor(NEAREST, Display.BLACK);
        tft.setCursor(4, 14);
        tft.print("nearest ");
        tft.print(nearest);
        tft.print(" mm at ");
        tft.print(nearestDegree);
        tft.print(" deg   ");
    }

    /** Bresenham's line, pixel by pixel. */
    private void drawLine(int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int stepX = x0 < x1 ? 1 : -1;
        int stepY = y0 < y1 ? 1 : -1;
        int error = dx + dy;
        int x = x0;
        int y = y0;
        while (true) {
            tft.drawPixel(x, y, color);
            if (x == x1 && y == y1) {
                return;
            }
            int doubled = 2 * error;
            if (doubled >= dy) {
                error += dy;
                x += stepX;
            }
            if (doubled <= dx) {
                error += dx;
                y += stepY;
            }
        }
    }
}
