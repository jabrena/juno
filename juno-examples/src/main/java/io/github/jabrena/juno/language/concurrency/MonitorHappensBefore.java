package io.github.jabrena.juno.language.concurrency;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;

/**
 * JLS 17.1 and 17.4.5: a monitor is reentrant, and an unlock happens-before a later lock of the same monitor.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class MonitorHappensBefore {
    static final class Guard {
    }

    private final Guard guard = new Guard();
    private int value;
    private int observed;

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Thread.sleep(100);

        int result = new MonitorHappensBefore().verify();
        Serial.print("monitor value ");
        Serial.println(result);
    }

    int verify() throws InterruptedException {
        Thread reader;
        synchronized (guard) {
            reader = Thread.startVirtualThread(this::readUnderMonitor);
            writeReentrantly();
        }
        reader.join();
        return observed;
    }

    private void writeReentrantly() {
        synchronized (guard) {
            value = 42;
        }
    }

    private void readUnderMonitor() {
        synchronized (guard) {
            observed = value;
        }
    }
}
