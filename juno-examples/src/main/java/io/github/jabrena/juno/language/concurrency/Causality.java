package io.github.jabrena.juno.language.concurrency;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;

/**
 * JLS 17.4.8: circular reasoning cannot create values out of thin air. Neither conditional write can occur unless a
 * read first observes the value that only the other conditional write could produce.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class Causality {
    private int x;
    private int y;
    private int firstRead;
    private int secondRead;

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Thread.sleep(100);

        int result = new Causality().verify();
        Serial.print("out of thin air ");
        Serial.println(result != 0);
    }

    int verify() throws InterruptedException {
        Thread first = Thread.startVirtualThread(this::first);
        Thread second = Thread.startVirtualThread(this::second);
        first.join();
        second.join();
        return firstRead | secondRead | x | y;
    }

    private void first() {
        firstRead = x;
        if (firstRead != 0) {
            y = 1;
        }
    }

    private void second() {
        secondRead = y;
        if (secondRead != 0) {
            x = 1;
        }
    }
}
