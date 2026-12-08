package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.hardware.display.Display;

/** The sky, the desert floor, and the pebbles that scroll along it to show the robot is moving. */
final class Scene {
    /** The y coordinate of the ground line: the robot's feet and the obstacles' bases stand on it. */
    static final int GROUND_Y = 140;
    static final int SKY = Display.color(24, 28, 64);
    static final int SAND = Display.color(196, 150, 90);
    private static final int GROUND_LINE = Display.color(240, 200, 120);
    private static final int PEBBLE = Display.color(120, 84, 48);
    private static final int PEBBLES = 6;
    private static final int PEBBLE_Y = GROUND_Y + 10;

    private final Display display;
    private final int[] pebbleX = new int[PEBBLES];

    Scene(Display display) {
        this.display = display;
    }

    void drawBackground() {
        display.fillRect(0, 0, display.width(), GROUND_Y, SKY);
        display.fillRect(0, GROUND_Y, display.width(), display.height() - GROUND_Y, SAND);
        display.fillRect(0, GROUND_Y, display.width(), 2, GROUND_LINE);
        drawSun();
        int spacing = display.width() / PEBBLES;
        for (int i = 0; i < PEBBLES; i++) {
            pebbleX[i] = i * spacing + (i * 17) % spacing;
            drawPebble(i, PEBBLE);
        }
    }

    void scroll(int speed) {
        for (int i = 0; i < PEBBLES; i++) {
            drawPebble(i, SAND);
            pebbleX[i] -= speed;
            if (pebbleX[i] < -6) {
                pebbleX[i] += display.width() + 6;
            }
            drawPebble(i, PEBBLE);
        }
    }

    private void drawPebble(int index, int color) {
        int row = index % 3;
        display.fillRect(pebbleX[index], PEBBLE_Y + row * 6, 4 + row, 2, color);
    }

    private void drawSun() {
        display.fillCircle(display.width() - 40, 34, 14, Display.color(250, 190, 70));
    }
}
