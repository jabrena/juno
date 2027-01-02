package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Audio;
import io.github.jabrena.juno.hardware.audio.Microphone;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * A one-button voice recorder for the Chain Captain. Button A starts recording from the microphone, a second press
 * stops it (a recording also stops by itself after three seconds), and a third press plays it back on the speaker;
 * the next press records anew. The 240 x 240 display draws the sound wave while it is captured and a playhead while it
 * plays. Every buffer is allocated once at startup.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainVoiceRecorder {
    private static final int SAMPLE_RATE = 8000;
    private static final int SAMPLES_PER_MILLI = SAMPLE_RATE / 1000;
    private static final int MAX_MILLIS = 3000;
    private static final int MAX_SAMPLES = MAX_MILLIS * SAMPLES_PER_MILLI;
    /** How far behind the clock the live view reads, so it only draws samples the microphone already wrote. */
    private static final int CAPTURE_LAG_MILLIS = 80;
    /** Dropped from the end of a stopped recording: the capture lag plus the click of the button press. */
    private static final int STOP_TRIM_MILLIS = 120;
    private static final int TARGET_PEAK = 30000;
    private static final int MAX_GAIN = 16;
    private static final int LIVE_DISPLAY_GAIN = 4;

    private static final int IDLE = 0;
    private static final int RECORDING = 1;
    private static final int READY = 2;
    private static final int PLAYING = 3;

    private static final int WIDTH = 240;
    private static final int WAVE_TOP = 56;
    private static final int WAVE_HEIGHT = 150;
    private static final int WAVE_MIDDLE = WAVE_TOP + WAVE_HEIGHT / 2;
    private static final int WAVE_HALF = WAVE_HEIGHT / 2 - 2;
    private static final int AXIS_COLOR = Display.color(64, 64, 64);

    private static final short[] RECORDING_BUFFER = new short[MAX_SAMPLES];
    private static final int[] COLUMN_MIN = new int[WIDTH];
    private static final int[] COLUMN_MAX = new int[WIDTH];

    private static Display display;
    private static Audio audio;
    private static Microphone microphone;
    private static Clock clock;

    private static int state = IDLE;
    private static int startMillis;
    private static int recorded;
    private static int scanned;
    private static int drawnColumns;

    private ChainCaptainVoiceRecorder() {
    }

    /** Waits for button A and cycles record, stop and play. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(500);

        display = MCU.getDisplay();
        audio = MCU.getAudio();
        microphone = MCU.getMicrophones()[0];
        clock = MCU.getClock();
        Button button = MCU.getButtons()[0];
        audio.setVolume(200);

        drawScreen("Recorder", Display.WHITE, "A: record");
        Serial.println("recorder ready: press A to record");

        while (true) {
            if (button.wasPressed()) {
                onPress();
            }
            if (state == RECORDING) {
                followRecording();
            } else if (state == PLAYING) {
                followPlayback();
            }
            Delay.millis(5);
        }
    }

    private static void onPress() {
        if (state == IDLE) {
            startRecording();
        } else if (state == RECORDING) {
            int elapsed = clock.millis() - startMillis;
            finishRecording(Math.max(0, elapsed - STOP_TRIM_MILLIS) * SAMPLES_PER_MILLI);
        } else if (state == READY) {
            startPlayback();
        } else {
            audio.stop();
            finishPlayback();
        }
    }

    private static void startRecording() {
        for (int index = 0; index < MAX_SAMPLES; index++) {
            RECORDING_BUFFER[index] = 0;
        }
        clearColumns();
        scanned = 0;
        drawnColumns = 0;
        if (!microphone.begin() || !microphone.record(RECORDING_BUFFER, MAX_SAMPLES, SAMPLE_RATE)) {
            drawScreen("Mic error", Display.RED, "A: retry");
            Serial.println("microphone did not start");
            return;
        }
        startMillis = clock.millis();
        state = RECORDING;
        drawScreen("Recording", Display.RED, "A: stop");
        Serial.println("recording");
    }

    /** Draws the columns whose samples the microphone has written by now, and stops after three seconds. */
    private static void followRecording() {
        int elapsed = clock.millis() - startMillis;
        int written = Math.min(MAX_SAMPLES, Math.max(0, elapsed - CAPTURE_LAG_MILLIS) * SAMPLES_PER_MILLI);
        while (scanned < written) {
            include(scanned, RECORDING_BUFFER[scanned]);
            scanned++;
        }
        int complete = column(written);
        while (drawnColumns < complete) {
            drawColumn(drawnColumns, LIVE_DISPLAY_GAIN, Display.RED);
            drawnColumns++;
        }
        if (!microphone.isRecording() && elapsed > MAX_MILLIS) {
            finishRecording(MAX_SAMPLES);
        }
    }

    private static void finishRecording(int samples) {
        microphone.end();
        recorded = Math.min(MAX_SAMPLES, samples);
        if (recorded == 0) {
            state = IDLE;
            drawScreen("Too short", Display.YELLOW, "A: record");
            Serial.println("recording too short");
            return;
        }
        int gain = normalize();
        state = READY;
        drawScreen("Recorded", Display.GREEN, "A: play");
        drawWave(Display.GREEN);
        Serial.print("recorded ms ");
        Serial.print(recorded / SAMPLES_PER_MILLI);
        Serial.print(" gain x");
        Serial.println(gain);
    }

    /** Amplifies the recording so its loudest sample nears {@link #TARGET_PEAK}, returning the integer gain used. */
    private static int normalize() {
        int peak = 1;
        for (int index = 0; index < recorded; index++) {
            int magnitude = Math.abs(RECORDING_BUFFER[index]);
            if (magnitude > peak) {
                peak = magnitude;
            }
        }
        int gain = Math.max(1, Math.min(MAX_GAIN, TARGET_PEAK / peak));
        clearColumns();
        for (int index = 0; index < recorded; index++) {
            int sample = RECORDING_BUFFER[index] * gain;
            RECORDING_BUFFER[index] = (short) sample;
            include(index, sample);
        }
        return gain;
    }

    private static void startPlayback() {
        if (!audio.play(RECORDING_BUFFER, recorded, SAMPLE_RATE)) {
            Serial.println("playback did not start");
            return;
        }
        startMillis = clock.millis();
        drawnColumns = 0;
        state = PLAYING;
        drawScreen("Playing", Display.CYAN, "A: stop");
        drawWave(Display.CYAN);
        Serial.println("playing");
    }

    /** Paints the columns already played in yellow, and returns to idle when the speaker is done. */
    private static void followPlayback() {
        int elapsed = clock.millis() - startMillis;
        int played = Math.min(recorded, elapsed * SAMPLES_PER_MILLI);
        int target = played >= recorded ? columns() : column(played);
        while (drawnColumns < target) {
            drawColumn(drawnColumns, 1, Display.YELLOW);
            drawnColumns++;
        }
        if (played >= recorded && !audio.isPlaying()) {
            finishPlayback();
        }
    }

    private static void finishPlayback() {
        state = IDLE;
        drawScreen("Played", Display.GREEN, "A: record");
        drawWave(Display.GREEN);
        Serial.println("played");
    }

    private static void clearColumns() {
        for (int column = 0; column < WIDTH; column++) {
            COLUMN_MIN[column] = 0;
            COLUMN_MAX[column] = 0;
        }
    }

    private static void include(int index, int sample) {
        int column = column(index);
        if (sample < COLUMN_MIN[column]) {
            COLUMN_MIN[column] = sample;
        }
        if (sample > COLUMN_MAX[column]) {
            COLUMN_MAX[column] = sample;
        }
    }

    private static int column(int sampleIndex) {
        return Math.min(WIDTH - 1, sampleIndex * WIDTH / MAX_SAMPLES);
    }

    private static int columns() {
        return recorded >= MAX_SAMPLES ? WIDTH : column(recorded) + 1;
    }

    private static void drawWave(int color) {
        int columns = columns();
        for (int column = 0; column < columns; column++) {
            drawColumn(column, 1, color);
        }
    }

    private static void drawColumn(int column, int gain, int color) {
        int top = WAVE_MIDDLE - scale(COLUMN_MAX[column], gain);
        int bottom = WAVE_MIDDLE - scale(COLUMN_MIN[column], gain);
        display.fillRect(column, top, 1, bottom - top + 1, color);
    }

    private static int scale(int sample, int gain) {
        int offset = sample * gain / (32768 / WAVE_HALF);
        return Math.max(-WAVE_HALF, Math.min(WAVE_HALF, offset));
    }

    private static void drawScreen(String title, int color, String hint) {
        display.fillScreen(Display.BLACK);
        display.setCursor(12, 16);
        display.setTextColor(color, Display.BLACK);
        display.setTextSize(3);
        display.print(title);
        display.fillRect(0, WAVE_MIDDLE, WIDTH, 1, AXIS_COLOR);
        display.setCursor(12, 218);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setTextSize(2);
        display.print(hint);
    }
}
