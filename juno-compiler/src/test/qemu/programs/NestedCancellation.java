package demo;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;
import java.util.concurrent.StructuredTaskScope;

@Board({ArduinoUnoR4WiFiBoard.class, RaspberryPico2WifiBoard.class, M5StackCoreP4xBoard.class})
public final class NestedCancellation {
    private static final class Guard {
    }

    private static final Guard LOCK = new Guard();

    private NestedCancellation() {
    }

    public static void main() throws Exception {
        // The slow task holds LOCK and owns an inner scope when the fast sibling wins and cancels it.
        try (var scope = StructuredTaskScope.open(
                StructuredTaskScope.Joiner.<String>anySuccessfulOrThrow())) {
            scope.fork(() -> {
                synchronized (LOCK) {
                    try (var inner = StructuredTaskScope.open()) {
                        inner.fork(() -> {
                            Thread.sleep(5000);
                            return "inner";
                        });
                        inner.join();
                    }
                }
                return "slow";
            });
            scope.fork(() -> {
                Thread.sleep(100);
                return "fast";
            });
            Serial.println(scope.join());
        }
        // The cancelled task's monitor must be free again.
        synchronized (LOCK) {
            Serial.println("lock free");
        }
        // The cancelled task and its inner subtask must have given their slots back: three more fit.
        final int[] done = {0, 0, 0};
        try (var scope = StructuredTaskScope.open()) {
            scope.fork(() -> { done[0] = 1; });
            scope.fork(() -> { done[1] = 10; });
            scope.fork(() -> { done[2] = 100; });
            scope.join();
        }
        Serial.println(done[0] + done[1] + done[2]);
    }
}
