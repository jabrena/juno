package io.github.jabrena.juno.api.hardware.serial;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Demonstrates integer output over a board's USB serial connection. The program opens the connection
 * at 115200 baud and prints the values {@code 0}, {@code 1}, {@code 2}, and so on, placing each value
 * on its own line and waiting one second between values.
 *
 * <p>After uploading the sketch, find the board's port and open a serial monitor at the same baud
 * rate:
 * <pre>{@code
 * arduino-cli board list
 * arduino-cli monitor -p <PORT> -c baudrate=115200
 * }</pre>
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, AiThinkerEsp32CamBoard.class, LilygoTDisplayS3Board.class,
        M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class SerialCounter {
    /**
     * Initializes USB serial output and prints an incrementing counter indefinitely.
     *
     * @param args ignored; Juno programs do not receive command-line arguments
     */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);

        int counter = 0;
        while (true) {
            Serial.println(counter);
            counter = counter + 1;
            Delay.millis(1000);
        }
    }
}
