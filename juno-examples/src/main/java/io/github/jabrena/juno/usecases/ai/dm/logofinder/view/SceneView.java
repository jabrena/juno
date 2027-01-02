package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.SceneImage;


/**
 * Draws {@link SceneImage} shrunk to fit the panel and marks icons on it in scene coordinates. Each panel pixel covers
 * a block of about 5x5 scene pixels; it is shaded from black to the ink color by the share of that block that is ink,
 * in {@value #SHADES} steps, so holes and strokes inside the icons stay visible, as in an area-averaged thumbnail.
 * Every scene row's ink runs are counted into the panel row they fall on, then each span of one shade becomes one
 * {@code fillRect}, and the black background costs nothing.
 *
 * @since 0.3.0
 */
public final class SceneView {
    private static final int SHADES = 8;

    private final Display display;
    private final int[] inkCounts;
    private final int[] columnStarts;
    private final int[] shades = new int[SHADES + 1];
    private final int width;
    private final int height;
    private final int left;
    private final int top;

    public SceneView(Display display) {
        this.display = display;
        if (SceneImage.WIDTH * display.height() <= display.width() * SceneImage.HEIGHT) {
            this.height = display.height();
            this.width = (SceneImage.WIDTH * height + SceneImage.HEIGHT / 2) / SceneImage.HEIGHT;
        } else {
            this.width = display.width();
            this.height = (SceneImage.HEIGHT * width + SceneImage.WIDTH / 2) / SceneImage.WIDTH;
        }
        this.left = (display.width() - width) / 2;
        this.top = (display.height() - height) / 2;
        this.inkCounts = new int[width];
        this.columnStarts = new int[width + 1];
        for (int column = 0; column <= width; column++) {
            // The first scene x whose panel column, x * width / WIDTH, is this one.
            columnStarts[column] = (column * SceneImage.WIDTH + width - 1) / width;
        }
        int red = (SceneImage.INK >> 11) & 0x1F;
        int green = (SceneImage.INK >> 5) & 0x3F;
        int blue = SceneImage.INK & 0x1F;
        for (int shade = 0; shade <= SHADES; shade++) {
            shades[shade] = ((red * shade / SHADES) << 11) | ((green * shade / SHADES) << 5) | (blue * shade / SHADES);
        }
    }

    /** Draws the scene centered on a black panel. */
    public void draw() {
        display.fillScreen(0);
        int offset = 0;
        int panelRow = 0;
        int rows = 0;
        for (int y = 0; y < SceneImage.HEIGHT; y++) {
            int target = y * height / SceneImage.HEIGHT;
            if (target != panelRow) {
                flush(panelRow, rows);
                panelRow = target;
                rows = 0;
            }
            rows++;
            int x = 0;
            boolean ink = false;
            while (x < SceneImage.WIDTH) {
                int length = SceneImage.byteAt(offset);
                offset++;
                if (ink && length > 0) {
                    count(x, x + length - 1);
                }
                x += length;
                ink = !ink;
            }
        }
        flush(panelRow, rows);
        display.flush();
    }

    /** Adds the ink run {@code [start, end]} of a scene row to the panel columns it covers. */
    private void count(int start, int end) {
        int last = end * width / SceneImage.WIDTH;
        for (int column = start * width / SceneImage.WIDTH; column <= last; column++) {
            int from = Math.max(start, columnStarts[column]);
            int to = Math.min(end + 1, columnStarts[column + 1]);
            inkCounts[column] += to - from;
        }
    }

    /** Fills panel row {@code panelRow}, made of {@code rows} scene rows, one span per shade, and clears the counts. */
    private void flush(int panelRow, int rows) {
        int column = 0;
        while (column < width) {
            int shade = shade(column, rows);
            int start = column;
            column++;
            while (column < width && shade(column, rows) == shade) {
                column++;
            }
            if (shade > 0) {
                display.fillRect(left + start, top + panelRow, column - start, 1, shades[shade]);
            }
        }
        for (int index = 0; index < width; index++) {
            inkCounts[index] = 0;
        }
    }

    /** The shade of panel pixel {@code column}: its share of ink, rounded to one of {@value #SHADES} steps. */
    private int shade(int column, int rows) {
        int samples = (columnStarts[column + 1] - columnStarts[column]) * rows;
        return (inkCounts[column] * SHADES + samples / 2) / samples;
    }

    /** Frames the icon at scene point ({@code sceneX}, {@code sceneY}) with a box and a circle. */
    public void mark(IconCatalog catalog, int sceneX, int sceneY, int color) {
        int x = left + sceneX * width / catalog.sceneWidth();
        int y = top + sceneY * height / catalog.sceneHeight();
        display.drawRect(x - 5, y - 5, 11, 11, color);
        display.drawCircle(x, y, 12, color);
        display.drawCircle(x, y, 13, color);
        display.flush();
    }

    /** Shows the grid the model saw for {@code icon}, enlarged, in the corner away from the mark. */
    public void inset(IconCatalog catalog, int icon, int[] features, int color) {
        int cell = Math.max(2, 72 / catalog.grid());
        int side = catalog.grid() * cell;
        int markX = left + catalog.centerX(icon) * width / catalog.sceneWidth();
        int x = markX > display.width() / 2 ? 4 : display.width() - side - 6;
        int y = 4;
        catalog.features(icon, features);
        display.fillRect(x - 2, y - 2, side + 4, side + 4, 0);
        display.drawRect(x - 2, y - 2, side + 4, side + 4, color);
        for (int row = 0; row < catalog.grid(); row++) {
            for (int column = 0; column < catalog.grid(); column++) {
                if (features[row * catalog.grid() + column] != 0) {
                    display.fillRect(x + column * cell, y + row * cell, cell, cell, Display.color(255, 32, 144));
                }
            }
        }
        display.flush();
    }
}
