package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.hardware.display.Display;

/** The score, the best score, and the title and game-over banners. */
final class Hud {
    private static final int TEXT = Display.color(250, 240, 210);
    private static final int ACCENT = Display.color(250, 190, 70);

    private final Display display;

    Hud(Display display) {
        this.display = display;
    }

    void showTitle() {
        display.setTextColor(ACCENT, Scene.SKY);
        display.setTextSize(3);
        display.setCursor(88, 40);
        display.print("JUNO RUN");
        display.setTextColor(TEXT, Scene.SKY);
        display.setTextSize(1);
        display.setCursor(91, 80);
        display.print("Press a button to start");
    }

    void showGameOver() {
        display.setTextColor(ACCENT, Scene.SKY);
        display.setTextSize(3);
        display.setCursor(79, 40);
        display.print("GAME OVER");
        display.setTextColor(TEXT, Scene.SKY);
        display.setTextSize(1);
        display.setCursor(79, 80);
        display.print("Press a button to run again");
    }

    void drawScore(int score, int best) {
        display.setTextColor(TEXT, Scene.SKY);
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
