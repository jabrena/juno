package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Audio;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Plays a rising scale on the CoreP4X's speaker through {@link MCU#getAudio()}, one note per half second, and names each
 * note's frequency over USB serial.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xSpeaker {
    private static final int[] SCALE_HZ = {262, 294, 330, 349, 392, 440, 494, 523};
    private static final int NOTE_MILLIS = 300;
    private static final int PAUSE_MILLIS = 200;
    private static final int REST_MILLIS = 2000;

    private CoreP4xSpeaker() {
    }

    /** Repeats the scale. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Audio audio = MCU.getAudio();
        audio.setVolume(128);
        while (true) {
            for (int note = 0; note < SCALE_HZ.length; note++) {
                audio.tone(SCALE_HZ[note], NOTE_MILLIS);
                Serial.print("tone ");
                Serial.println(SCALE_HZ[note]);
                Delay.millis(NOTE_MILLIS + PAUSE_MILLIS);
            }
            Delay.millis(REST_MILLIS);
        }
    }
}
