package io.github.jabrena.juno.usecases.runner.view;

import io.github.jabrena.juno.hardware.display.Display;

/** The score, the best score, and the title and game-over banners, in the palette's text colors. */
final class Hud {
    /** The built-in font's character width at text size 1. */
    private static final int CHARACTER_WIDTH = 6;
    private static final int STATUS_Y = 6;

    private final Display display;
    private final Palette palette;

    Hud(Display display, Palette palette) {
        this.display = display;
        this.palette = palette;
    }

    /** The game's name, the part of the day it is painted for, and how to start. */
    void showTitle(String period) {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(3);
        display.setCursor(88, 40);
        display.print("JUNO RUN");
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor((display.width() - period.length() * CHARACTER_WIDTH) / 2, 68);
        display.print(period);
        display.setCursor(91, 80);
        display.print("Press a button to start");
    }

    /**
     * The game's name on the splash screen and, under it, the part of the day being shown; both sit below the clouds'
     * rows, so the clouds drift past without crossing them, and right of the running robot.
     */
    void showSplash(String period) {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(3);
        display.setCursor(88, 86);
        display.print("JUNO RUN");
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor((display.width() - period.length() * CHARACTER_WIDTH) / 2, 118);
        display.print(period);
    }

    /** The splash screen's progress line in the top corner, above the clouds, followed by {@code dots} dots. */
    void drawStatus(String status, int dots) {
        display.fillRect(0, STATUS_Y, display.width() / 2, 8, palette.sky());
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(8, STATUS_Y);
        display.print(status);
        for (int dot = 0; dot < dots; dot++) {
            display.print('.');
        }
    }

    void showGameOver() {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(3);
        display.setCursor(79, 40);
        display.print("GAME OVER");
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(79, 80);
        display.print("Press a button to run again");
    }

    void drawScore(int score, int best) {
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(8, 6);
        display.print("HI ");
        printPadded(best);
        display.print("  ");
        printPadded(score);
    }

    /** Prints a five-digit, zero-padded number one character at a time: no string is built. */
    private void printPadded(int value) {
        for (int divisor = 10000; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + (value / divisor) % 10));
        }
    }
}
