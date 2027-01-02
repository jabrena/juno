package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Audio;
import io.github.jabrena.juno.hardware.audio.Microphone;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;
import io.github.jabrena.juno.util.Delay;

/**
 * Records three seconds with the CoreP4X's left and right microphones at the same time, each into its own buffer, then
 * plays either one back. The screen has three buttons: LEFT and RIGHT play that microphone's recording and RECORD makes a
 * new one. After each recording the peak level of both sides is shown and printed, so covering one microphone while
 * recording tells them apart. The two buffers are allocated once, in PSRAM: together
 * they are larger than the arena.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xVoiceRecorder {
    private static final int SAMPLE_RATE = 8000;
    private static final int SECONDS = 3;
    private static final int SAMPLES = SAMPLE_RATE * SECONDS;
    /** Dropped from the start: the click of the microphones powering up. */
    private static final int SETTLE_SAMPLES = SAMPLE_RATE / 4;
    private static final int BUTTON_HEIGHT = 90;

    private static final short[] LEFT = ExternalMemory.newShortArray(SAMPLES);
    private static final short[] RIGHT = ExternalMemory.newShortArray(SAMPLES);

    private CoreP4xVoiceRecorder() {
    }

    /** Records once at startup, then follows the three buttons. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        MultiTouchScreen touch = MCU.getTouchScreen();
        Audio audio = MCU.getAudio();
        Microphone[] microphones = MCU.getMicrophones();
        audio.setVolume(200);

        record(display, microphones);
        boolean wasPressed = false;
        while (true) {
            boolean pressed = touch.readTouch();
            if (pressed && !wasPressed && touch.touchY() >= display.height() - BUTTON_HEIGHT) {
                int button = touch.touchX() * 3 / display.width();
                if (button == 1) {
                    record(display, microphones);
                } else {
                    play(audio, button == 0 ? LEFT : RIGHT, button == 0 ? "left" : "right");
                }
            }
            wasPressed = pressed;
            Delay.millis(10);
        }
    }

    private static void record(Display display, Microphone[] microphones) {
        screen(display, "Recording...", Display.RED);
        Serial.println("recording both microphones");
        if (!microphones[0].record(LEFT, SAMPLES, SAMPLE_RATE) || !microphones[1].record(RIGHT, SAMPLES, SAMPLE_RATE)) {
            Serial.println("the microphones did not start");
        }
        while (microphones[0].isRecording() || microphones[1].isRecording()) {
            Delay.millis(10);
        }
        microphones[0].end();
        microphones[1].end();

        int left = peak(LEFT);
        int right = peak(RIGHT);
        screen(display, "Recorded", Display.GREEN);
        level(display, 0, "left ", left);
        level(display, 1, "right", right);
        Serial.print("peak left ");
        Serial.print(left);
        Serial.print(" right ");
        Serial.println(right);
    }

    private static void play(Audio audio, short[] samples, String side) {
        Serial.print("playing ");
        Serial.println(side);
        audio.play(samples, SAMPLES, SAMPLE_RATE);
    }

    private static int peak(short[] samples) {
        int peak = 0;
        for (int index = SETTLE_SAMPLES; index < SAMPLES; index++) {
            peak = Math.max(peak, Math.abs(samples[index]));
        }
        return peak;
    }

    private static void screen(Display display, String title, int color) {
        display.fillScreen(Display.BLACK);
        display.setCursor(12, 16);
        display.setTextColor(color, Display.BLACK);
        display.setTextSize(3);
        display.print(title);
        button(display, 0, "LEFT");
        button(display, 1, "RECORD");
        button(display, 2, "RIGHT");
    }

    private static void button(Display display, int index, String label) {
        int width = display.width() / 3;
        int top = display.height() - BUTTON_HEIGHT;
        display.fillRect(index * width + 4, top, width - 8, BUTTON_HEIGHT - 8, Display.BLUE);
        display.setCursor(index * width + 14, top + 32);
        display.setTextColor(Display.WHITE, Display.BLUE);
        display.setTextSize(2);
        display.print(label);
    }

    private static void level(Display display, int row, String label, int peak) {
        int top = 70 + row * 50;
        display.setCursor(12, top);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setTextSize(2);
        display.print(label);
        display.fillRect(90, top, (display.width() - 100) * peak / 32768, 24, Display.GREEN);
    }
}
