package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Audio;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/** Plays a distinct tone for the Chain Captain's PREV, OK and NEXT buttons and reports the power-key event. */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainButtonsSpeaker {
    private static final int BUTTON_PREVIOUS = 0;
    private static final int BUTTON_OK = 1;
    private static final int BUTTON_NEXT = 2;
    private static final int POWER_BUTTON = 3;

    private static final int TONE_PREVIOUS = 440;
    private static final int TONE_OK = 660;
    private static final int TONE_NEXT = 880;
    private static final int TONE_POWER = 990;
    private static final int TONE_DURATION_MILLIS = 180;

    private ChainCaptainButtonsSpeaker() {
    }

    /** Initializes the 240x240 display, plays tones for A/B/C, and reports a short PMIC power-key event. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(500);

        Display display = MCU.getDisplay();
        Audio audio = MCU.getAudio();
        Button[] buttons = MCU.getButtons();
        audio.setVolume(96);
        showReady(display);

        while (true) {
            pollButton(buttons[BUTTON_PREVIOUS], audio, display, TONE_PREVIOUS, "PREV", Display.RED);
            pollButton(buttons[BUTTON_OK], audio, display, TONE_OK, "OK", Display.GREEN);
            pollButton(buttons[BUTTON_NEXT], audio, display, TONE_NEXT, "NEXT", Display.BLUE);
            pollButton(buttons[POWER_BUTTON], audio, display, TONE_POWER, "POWER", Display.MAGENTA);
            Delay.millis(10);
        }
    }

    private static void pollButton(Button button, Audio audio, Display display, int frequency, String name, int color) {
        if (button.wasPressed()) {
            audio.tone(frequency, TONE_DURATION_MILLIS);
            display.fillScreen(color);
            display.setCursor(24, 40);
            display.setTextColor(Display.BLACK, color);
            display.setTextSize(3);
            display.println(name);
            display.setTextSize(2);
            display.println("tone");
            display.setTextSize(1);
            display.println("Press PREV, OK, NEXT or POWER");
            Serial.print("button ");
            Serial.print(name);
            Serial.print(" tone ");
            Serial.println(frequency);
        }
    }

    private static void showReady(Display display) {
        display.fillScreen(Display.BLACK);
        display.setCursor(16, 24);
        display.setTextColor(Display.GREEN, Display.BLACK);
        display.setTextSize(2);
        display.println("Captain audio");
        display.setTextSize(1);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.println("240 x 240 JD9853A");
        display.println("Press PREV, OK, NEXT or POWER");
    }
}
