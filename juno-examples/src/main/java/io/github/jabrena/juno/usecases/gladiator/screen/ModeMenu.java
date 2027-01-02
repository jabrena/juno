package io.github.jabrena.juno.usecases.gladiator.screen;

import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.usecases.gladiator.view.Hud;
import io.github.jabrena.juno.usecases.gladiator.view.View;
import io.github.jabrena.juno.usecases.gladiator.view.ViewList;
import io.github.jabrena.juno.util.Delay;

/**
 * Selects a local duel or the original multi-board network game.
 *
 * @since 0.1.0
 */
public final class ModeMenu {
    public static final int SOLO = 0;
    public static final int MULTIPLAYER = 1;

    private static final int BUTTON_X = 20;
    private static final int BUTTON_WIDTH = 280;
    private static final int BUTTON_HEIGHT = 55;
    private static final int FIRST_BUTTON_Y = 76;
    private static final int BUTTON_GAP = 14;

    private ModeMenu() {
    }

    public static int choose(TftTouchShield tft, boolean soloAvailable) {
        draw(tft, soloAvailable);
        while (true) {
            if (!tft.readTouch()) {
                Delay.millis(10);
                continue;
            }
            int mode = modeAt(tft.touchX(), tft.touchY(), soloAvailable);
            waitForRelease(tft);
            if (mode >= 0) {
                return mode;
            }
        }
    }

    public static int modeAt(int x, int y, boolean soloAvailable) {
        if (x < BUTTON_X || x >= BUTTON_X + BUTTON_WIDTH) {
            return -1;
        }
        if (y >= FIRST_BUTTON_Y && y < FIRST_BUTTON_Y + BUTTON_HEIGHT) {
            return soloAvailable ? SOLO : -1;
        }
        int multiplayerY = FIRST_BUTTON_Y + BUTTON_HEIGHT + BUTTON_GAP;
        return y >= multiplayerY && y < multiplayerY + BUTTON_HEIGHT ? MULTIPLAYER : -1;
    }

    private static void draw(TftTouchShield tft, boolean soloAvailable) {
        tft.fillScreen(ViewList.BACKGROUND);
        Hud.centered(tft, "CHOOSE GAME", 16, 3, View.WALL, ViewList.BACKGROUND);
        button(tft, FIRST_BUTTON_Y, "SOLO", soloAvailable ? "ONE BOARD - YOU VS CPU" : "NOT ON THIS BOARD",
                soloAvailable ? TftTouchShield.YELLOW : TftTouchShield.GRAY);
        button(tft, FIRST_BUTTON_Y + BUTTON_HEIGHT + BUTTON_GAP, "MULTIPLAYER", "ARENA + TWO GLADIATOR BOARDS",
                TftTouchShield.CYAN);
    }

    private static void button(TftTouchShield tft, int y, String label, String detail, int color) {
        tft.fillRect(BUTTON_X, y, BUTTON_WIDTH, BUTTON_HEIGHT, Hud.PANEL);
        tft.fillRect(BUTTON_X, y, 6, BUTTON_HEIGHT, color);
        tft.setTextSize(2);
        tft.setTextColor(color, Hud.PANEL);
        tft.setCursor(BUTTON_X + 16, y + 10);
        tft.print(label);
        tft.setTextSize(1);
        tft.setTextColor(TftTouchShield.WHITE, Hud.PANEL);
        tft.setCursor(BUTTON_X + 16, y + 36);
        tft.print(detail);
    }

    private static void waitForRelease(TftTouchShield tft) {
        int misses = 0;
        while (misses < 3) {
            if (tft.readTouch()) {
                misses = 0;
            } else {
                misses = misses + 1;
            }
            Delay.millis(10);
        }
    }
}
