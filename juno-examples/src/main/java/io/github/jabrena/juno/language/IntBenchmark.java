package io.github.jabrena.juno.language;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;

/**
 * An {@code int}-only CPU benchmark (N-Queens by bitmask recursion and a sieve of Eratosthenes over an {@code int[]}),
 * small enough for every backend, so the same program compares code generators: build it with and without
 * {@code -Djuno.backend=llvm} and compare the reported microseconds.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class, LilygoTDisplayS3Board.class,
        M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class IntBenchmark {
    private static final int RUNS = 5;
    private static final int SIEVE_SIZE = 10_000;
    private static final int PRIMES_BELOW_SIEVE_SIZE = 1_229;

    // The board size is read back from memory after each start timestamp: queens() has no side effects, so an
    // optimizing code generator could otherwise compute it once, outside the timed region.
    private static int size;

    private IntBenchmark() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(115_200);
        Clock clock = MCU.getClock();
        int[] composite = new int[SIEVE_SIZE];
        // The rounds repeat, each after a pause long enough for a serial monitor started after the upload to attach.
        for (int round = 1; ; round++) {
            Thread.sleep(5_000);
            Serial.print("Int benchmark round ");
            Serial.println(round);
            for (int n = 8; n <= 12; n += 2) {
                int fastest = Integer.MAX_VALUE;
                int solutions = 0;
                size = n;
                for (int run = 0; run < RUNS; run++) {
                    int start = clock.micros();
                    solutions = queens(size);
                    fastest = Math.min(fastest, clock.micros() - start);
                }
                Serial.print("queens n=");
                Serial.print(n);
                Serial.print(" solutions=");
                Serial.print(solutions);
                Serial.print(" best=");
                Serial.print(fastest);
                Serial.println("us");
            }
            int fastest = Integer.MAX_VALUE;
            int primes = 0;
            for (int run = 0; run < RUNS; run++) {
                int start = clock.micros();
                primes = sieve(composite);
                fastest = Math.min(fastest, clock.micros() - start);
            }
            Serial.print("sieve primes=");
            Serial.print(primes);
            Serial.print(primes == PRIMES_BELOW_SIEVE_SIZE ? " ok" : " WRONG");
            Serial.print(" best=");
            Serial.print(fastest);
            Serial.println("us");
        }
    }

    private static int queens(int n) {
        return place((1 << n) - 1, 0, 0, 0);
    }

    private static int place(int all, int columns, int leftDiagonals, int rightDiagonals) {
        if (columns == all) {
            return 1;
        }
        int count = 0;
        int free = all & ~(columns | leftDiagonals | rightDiagonals);
        while (free != 0) {
            int queen = free & -free;
            free -= queen;
            count += place(all, columns | queen, (leftDiagonals | queen) << 1, (rightDiagonals | queen) >>> 1);
        }
        return count;
    }

    private static int sieve(int[] composite) {
        for (int index = 0; index < composite.length; index++) {
            composite[index] = 0;
        }
        int primes = 0;
        for (int candidate = 2; candidate < composite.length; candidate++) {
            if (composite[candidate] == 0) {
                primes++;
                for (int multiple = candidate * 2; multiple < composite.length; multiple += candidate) {
                    composite[multiple] = 1;
                }
            }
        }
        return primes;
    }
}
