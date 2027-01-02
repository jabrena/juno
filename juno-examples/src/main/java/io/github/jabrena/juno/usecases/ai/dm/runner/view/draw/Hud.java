package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;

/**
 * The score, the best score, the frame rate, and the title and game-over banners, in the palette's text colors.
 *
 * @since 0.3.0
 */
public final class Hud {
    /** The built-in font's character width at text size 1. */
    private static final int CHARACTER_WIDTH = 6;
    private static final int STATUS_Y = 6;
    /** "FPS" and up to three digits, right-aligned in the score row; the CPU tag sits just left of it. */
    private static final int FPS_CHARACTERS = 7;
    private static final int PAUSE_LEFT = 76;
    private static final int PAUSE_TOP = 22;
    private static final int PAUSE_WIDTH = 168;
    private static final int PAUSE_HEIGHT = 96;

    private final Display display;
    private final Palette palette;

    public Hud(Display display, Palette palette) {
        this.display = display;
        this.palette = palette;
    }

    /** The game's name, the part of the day it is painted for, and how to start. */
    public void showTitle(String period) {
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
    public void showSplash(String period) {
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
    public void drawStatus(String status, int dots) {
        display.fillRect(0, STATUS_Y, display.width() / 2, 8, palette.sky());
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(8, STATUS_Y);
        display.print(status);
        for (int dot = 0; dot < dots; dot++) {
            display.print('.');
        }
    }

    /** The two players, the chosen one marked, and which button does what; MACHINE is dimmed without a model. */
    public void showModes(boolean machineChosen, boolean machineReady) {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(3);
        display.setCursor(88, 34);
        display.print("JUNO RUN");
        display.setTextSize(2);
        drawOption(100, 70, "HUMAN", !machineChosen, true);
        drawOption(100, 94, "MACHINE", machineChosen, machineReady);
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(70, 120);
        display.print(machineReady ? "KEY: change   BOOT: start" : "No model linked: BOOT starts");
    }

    /** A framed box over the frozen run: PAUSED, then CONTINUE and TITLE with the chosen one marked. */
    public void showPause(boolean continueChosen) {
        display.fillRect(PAUSE_LEFT, PAUSE_TOP, PAUSE_WIDTH, PAUSE_HEIGHT, palette.sky());
        display.drawRect(PAUSE_LEFT, PAUSE_TOP, PAUSE_WIDTH, PAUSE_HEIGHT, palette.accent());
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(2);
        display.setCursor(124, PAUSE_TOP + 8);
        display.print("PAUSED");
        drawOption(PAUSE_LEFT + 8, PAUSE_TOP + 32, "CONTINUE", continueChosen, true);
        drawOption(PAUSE_LEFT + 8, PAUSE_TOP + 54, "TITLE", !continueChosen, true);
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(PAUSE_LEFT + 20, PAUSE_TOP + 80);
        display.print("KEY: change  BOOT: ok");
    }

    private void drawOption(int x, int y, String name, boolean chosen, boolean available) {
        display.setTextColor(chosen ? palette.accent() : available ? palette.text() : palette.sun(), palette.sky());
        display.setCursor(x, y);
        display.print(chosen ? "> " : "  ");
        display.print(name);
        display.print(chosen ? " <" : "  ");
    }

    /** Marks a run the machine plays, in the score row, left of the frame rate. */
    public void showMachineTag() {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(1);
        display.setCursor(fpsLeft() - 4 * CHARACTER_WIDTH, STATUS_Y);
        display.print("CPU");
    }

    /** The frames drawn in the last second, right-aligned in the score row; blanks stand in for missing digits. */
    public void drawFps(int fps) {
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(fpsLeft(), STATUS_Y);
        display.print("FPS ");
        int shown = fps > 999 ? 999 : fps < 0 ? 0 : fps;
        boolean started = false;
        for (int divisor = 100; divisor > 0; divisor /= 10) {
            int digit = (shown / divisor) % 10;
            started = started || digit > 0 || divisor == 1;
            display.print(started ? (char) ('0' + digit) : ' ');
        }
    }

    private int fpsLeft() {
        return display.width() - FPS_CHARACTERS * CHARACTER_WIDTH - 8;
    }

    public void showGameOver() {
        display.setTextColor(palette.accent(), palette.sky());
        display.setTextSize(3);
        display.setCursor(79, 40);
        display.print("GAME OVER");
        display.setTextColor(palette.text(), palette.sky());
        display.setTextSize(1);
        display.setCursor(79, 80);
        display.print("Press a button to run again");
    }

    public void drawScore(int score, int best) {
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
