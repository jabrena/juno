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

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The board-supported atomic-cell subset: {@link AtomicInteger}, {@link AtomicLong} and {@link AtomicBoolean}.
 *
 * <p>Two workers update the numeric cells without a lock. They then compete for a one-time Boolean claim with
 * {@code compareAndSet}; exactly one worker can win it. The owner uses {@code getAndSet} to reset and restore that
 * flag after the workers have joined. Every cell is allocated once before the workers start.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class, AiThinkerEsp32CamBoard.class,
        M5StackCardputerBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class Atomics {
    private static final int ROUNDS = 100;

    private final AtomicInteger integer = new AtomicInteger();
    private final AtomicLong longValue = new AtomicLong();
    private final AtomicBoolean claimed = new AtomicBoolean();
    private final AtomicInteger winners = new AtomicInteger();

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);

        Atomics example = new Atomics();
        example.verify();
        Serial.println("AtomicInteger " + example.integer.get() + ", expected " + 2 * ROUNDS);
        Serial.println("AtomicLong " + example.longValue.get() + ", expected " + 4L * ROUNDS);
        // Two prints: the whole line would pass the board's 31-character runtime String limit.
        Serial.print("AtomicBoolean winners " + example.winners.get());
        Serial.println(", flag " + example.claimed.get());
    }

    int verify() throws InterruptedException {
        Thread first = Thread.startVirtualThread(this::worker);
        Thread second = Thread.startVirtualThread(this::worker);
        first.join();
        second.join();

        boolean wasClaimed = claimed.getAndSet(false);
        if (!wasClaimed || winners.get() != 1) {
            throw new AssertionError("AtomicBoolean claim was not unique");
        }
        if (!claimed.compareAndSet(false, true)) {
            throw new AssertionError("AtomicBoolean compareAndSet failed");
        }
        return integer.get() + (int) longValue.get();
    }

    private void worker() {
        for (int round = 0; round < ROUNDS; round++) {
            integer.incrementAndGet();
            longValue.addAndGet(2L);
        }
        if (claimed.compareAndSet(false, true)) {
            winners.incrementAndGet();
        }
    }
}
