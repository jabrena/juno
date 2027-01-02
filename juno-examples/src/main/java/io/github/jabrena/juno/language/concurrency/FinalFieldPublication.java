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
 * JLS 17.5: when a reference published after construction is observed, the constructor's write to its final field and
 * the initialized contents of the array reached through another final field are observed too. Publication itself is
 * deliberately racy here, so the bounded reader is allowed not to see it.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class FinalFieldPublication {
    private static final int ATTEMPTS = 10_000;

    static final class Value {
        final int answer;
        final int[] nested = new int[1];

        Value(int answer) {
            this.answer = answer;
            nested[0] = answer;
        }
    }

    private volatile boolean readerStarted;
    private Value published;
    private int observed = -1;

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Thread.sleep(100);

        int result = new FinalFieldPublication().verify();
        Serial.print("final value ");
        Serial.println(result);
    }

    int verify() throws InterruptedException {
        Thread reader = Thread.startVirtualThread(this::readPublished);
        while (!readerStarted) {
            Thread.yield();
        }
        published = new Value(42);
        reader.join();
        return observed;
    }

    private void readPublished() {
        readerStarted = true;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Value value = published;
            if (value != null) {
                observed = value.answer == value.nested[0] ? value.answer : -2;
                return;
            }
            Thread.yield();
        }
    }
}
