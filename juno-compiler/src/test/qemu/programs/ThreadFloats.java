package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

/**
 * Threads that use the FPU beside one that never does, switching at every round. FreeRTOS saves a task's floating-point
 * registers on its stack, so a runtime that shares one stack between threads has to swap that part too: on the RISC-V
 * CoreP4X with one carrier it did not, and the thread without floats was reported as a stack overflow.
 */
@Board({ArduinoUnoR4WiFiBoard.class, RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, LilygoTDisplayS3Board.class,
        AiThinkerEsp32CamBoard.class, M5StackCoreP4xBoard.class})
public final class ThreadFloats {
    static final int ROUNDS = 200;
    static final float[] SUMS = new float[2];
    static int count;

    static void accumulate(int index, float step) {
        float sum = 0.0f;
        for (int round = 0; round < ROUNDS; round++) {
            sum = sum * 0.5f + step;
            Thread.yield();
        }
        SUMS[index] = sum;
    }

    static void count() {
        int total = 0;
        for (int round = 0; round < ROUNDS; round++) {
            total += round;
            Thread.yield();
        }
        count = total;
    }

    public static void main() throws Exception {
        Thread halves = Thread.startVirtualThread(() -> accumulate(0, 1.5f));
        Thread integers = Thread.startVirtualThread(ThreadFloats::count);
        Thread quarters = Thread.startVirtualThread(() -> accumulate(1, 0.25f));
        halves.join();
        integers.join();
        quarters.join();
        Serial.println((int) (SUMS[0] * 1000.0f));
        Serial.println(count);
        Serial.println((int) (SUMS[1] * 1000.0f));
    }
}
