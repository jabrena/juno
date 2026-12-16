package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;

import java.io.IOException;
import java.io.InputStream;

/**
 * Draws the scene thumbnail ({@code SCENE.565}) centered on the panel, one row at a time through a row buffer, and
 * marks icons on it in scene coordinates. Runs of one color become one {@code fillRect}, so the black background costs
 * little.
 */
public final class SceneView {
    private final Display display;
    private final byte[] row;
    private int width;
    private int height;
    private int left;
    private int top;

    public SceneView(Display display) {
        this.display = display;
        this.row = new byte[display.width() * 2];
    }

    /** Streams the thumbnail onto the panel; returns false when the resource is missing or wider than the panel. */
    public boolean draw(InputStream input) throws IOException {
        if (input == null || !readFully(input, row, 4)) {
            return false;
        }
        width = ((row[0] & 0xFF) << 8) | (row[1] & 0xFF);
        height = ((row[2] & 0xFF) << 8) | (row[3] & 0xFF);
        if (width > display.width() || height > display.height()) {
            return false;
        }
        left = (display.width() - width) / 2;
        top = (display.height() - height) / 2;
        display.fillScreen(0);
        for (int y = 0; y < height; y++) {
            if (!readFully(input, row, width * 2)) {
                return false;
            }
            int runStart = 0;
            int runColor = color(0);
            for (int x = 1; x <= width; x++) {
                int next = x < width ? color(x) : -1;
                if (next != runColor) {
                    if (runColor != 0) {
                        display.fillRect(left + runStart, top + y, x - runStart, 1, runColor);
                    }
                    runStart = x;
                    runColor = next;
                }
            }
        }
        display.flush();
        return true;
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

    private int color(int x) {
        return ((row[2 * x] & 0xFF) << 8) | (row[2 * x + 1] & 0xFF);
    }

    private static boolean readFully(InputStream input, byte[] buffer, int length) throws IOException {
        int offset = 0;
        while (offset < length) {
            int read = input.read(buffer, offset, length - offset);
            if (read <= 0) {
                return false;
            }
            offset += read;
        }
        return true;
    }
}
