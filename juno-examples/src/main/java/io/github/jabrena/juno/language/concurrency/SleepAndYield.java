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
 * JLS 17.3: sleeping and yielding do not release an owned monitor and add no memory-model synchronization edge.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class SleepAndYield {
    static final class Guard {
    }

    private final Guard guard = new Guard();
    private volatile boolean attempting;
    private volatile boolean entered;

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Thread.sleep(100);

        int result = new SleepAndYield().verify();
        Serial.print("monitor retained ");
        Serial.println(result == 1);
    }

    int verify() throws InterruptedException {
        Thread contender;
        boolean enteredWhileOwned;
        synchronized (guard) {
            contender = Thread.startVirtualThread(this::contend);
            while (!attempting) {
                Thread.yield();
            }
            Thread.yield();
            Thread.sleep(5);
            enteredWhileOwned = entered;
        }
        contender.join();
        return !enteredWhileOwned && entered ? 1 : 0;
    }

    private void contend() {
        attempting = true;
        synchronized (guard) {
            entered = true;
        }
    }
}
