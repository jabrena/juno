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

import java.util.concurrent.locks.ReentrantLock;

/**
 * A small, board-ready example of a concrete {@link ReentrantLock}.
 *
 * <p>The two workers increment one counter under the lock. {@code incrementWhileHeld} acquires the same lock again,
 * demonstrating reentrancy; the final increment uses the zero-argument {@code tryLock} form. Every acquisition is
 * paired with an unlock in a {@code finally} block.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class Locks {
    private static final int ROUNDS = 100;

    private final ReentrantLock lock = new ReentrantLock();
    private int counter;

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);

        Locks example = new Locks();
        int value = example.verify();
        Serial.println("lock counter " + value + ", expected " + (2 * ROUNDS + 1));
    }

    int verify() throws InterruptedException {
        Thread first = Thread.startVirtualThread(this::worker);
        Thread second = Thread.startVirtualThread(this::worker);
        first.join();
        second.join();

        if (lock.tryLock()) {
            try {
                counter++;
            } finally {
                lock.unlock();
            }
        }
        return counter;
    }

    private void worker() {
        for (int round = 0; round < ROUNDS; round++) {
            lock.lock();
            try {
                incrementWhileHeld();
            } finally {
                lock.unlock();
            }
        }
    }

    private void incrementWhileHeld() {
        lock.lock();
        try {
            counter++;
        } finally {
            lock.unlock();
        }
    }
}
