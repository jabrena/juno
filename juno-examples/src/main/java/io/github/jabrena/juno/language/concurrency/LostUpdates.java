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

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Four ways to increment one shared counter from two virtual threads. {@code counter++} is a read, an add and a write, and the scheduler may switch threads between
 * them, so the plain field can lose updates. {@code volatile} does not fix that: it makes each read and write visible
 * to the other thread, but the read-modify-write as a whole is still not atomic. A monitor, a lock or an atomic cell
 * makes the increment indivisible, so their totals are exact.
 *
 * <p>The plain and volatile totals depend on how the threads interleave, so they can fall short of the expected value
 * on any run. The other three always reach it.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class LostUpdates {
    private static final int INCREMENTS = 1000;
    private static final int EXPECTED = 2 * INCREMENTS;

    private int plainCounter;
    private volatile int volatileCounter;
    private int synchronizedCounter;
    private int lockedCounter;
    private final ReentrantLock lock = new ReentrantLock();
    private final AtomicInteger atomicCounter = new AtomicInteger();

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);

        LostUpdates example = new LostUpdates();
        example.countInParallel();
        example.report();
    }

    /** Two virtual threads each perform {@code INCREMENTS} increments of every counter, then the owner joins them. */
    private void countInParallel() throws InterruptedException {
        Thread first = Thread.startVirtualThread(this::increment);
        Thread second = Thread.startVirtualThread(this::increment);
        first.join();
        second.join();
    }

    private void increment() {
        for (int i = 0; i < INCREMENTS; i++) {
            plainCounter++;
            volatileCounter++;

            synchronized (this) {
                synchronizedCounter++;
            }

            lock.lock();
            try {
                lockedCounter++;
            } finally {
                lock.unlock();
            }

            atomicCounter.incrementAndGet();
        }
    }

    private void report() {
        Serial.println("expected " + EXPECTED);
        Serial.println("plain " + plainCounter);
        Serial.println("volatile " + volatileCounter);
        Serial.println("synchronized " + synchronizedCounter);
        Serial.println("locked " + lockedCounter);
        Serial.println("atomic " + atomicCounter.get());
    }
}
