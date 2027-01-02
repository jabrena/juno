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
 * Times the object-model features one tight loop at a time: interface calls with one and three implementations, a
 * virtual call from an inherited method, lambdas and method references, {@code instanceof}, a two-dimensional array,
 * an exception caught three frames down and a {@code try} that never throws. Build it with and without
 * {@code -Djuno.backend=llvm} and compare the reported nanoseconds per operation; the checksums must match.
 *
 * <p>Everything a kernel touches is allocated once before the rounds start, so the timed loops allocate nothing but
 * the exception {@code throw-catch} throws on every other operation (Juno has no {@code Throwable}-typed fields to
 * keep one in); that cost, the collections it causes included, is the same for both backends. The operands come from an array seeded from an analog read, and every result feeds the
 * printed checksum, so an optimizing code generator can neither fold a loop at compile time nor drop it.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class, LilygoTDisplayS3Board.class,
        M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class ObjectModelBenchmark {
    private static final int RUNS = 5;
    private static final int ITERATIONS = 20_000;
    private static final int MASK = 15;

    // Read back from memory inside every kernel, so the loop bounds are not compile-time constants.
    private static int iterations;
    private static final int[] VALUES = new int[MASK + 1];

    /** The exception the throwing kernels raise: no message, so constructing it is cheap. */
    static final class Miss extends RuntimeException {
    }

    interface Shape {
        int area(int scale);
    }

    static final class Square implements Shape {
        public int area(int scale) {
            return scale * scale;
        }
    }

    static final class Triangle implements Shape {
        public int area(int scale) {
            return scale * scale / 2;
        }
    }

    static final class Ring implements Shape {
        public int area(int scale) {
            return scale * 3 + 1;
        }
    }

    abstract static class Counter {
        abstract int step(int value);

        int apply(int value) {
            return step(value) + 1;
        }
    }

    static final class Doubler extends Counter {
        int step(int value) {
            return value * 2;
        }
    }

    interface Operation {
        int apply(int value);
    }

    static final class Offset {
        private final int amount;

        Offset(int amount) {
            this.amount = amount;
        }

        int add(int value) {
            return value + amount;
        }
    }

    private static final Shape[] SAME = {new Square(), new Square(), new Square()};
    private static final Shape[] MIXED = {new Square(), new Triangle(), new Ring()};
    private static final Counter COUNTER = new Doubler();
    private static final int[][] GRID = new int[MASK + 1][MASK + 1];

    private ObjectModelBenchmark() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(115_200);
        Clock clock = MCU.getClock();
        int seed = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0")) * 0;
        for (int index = 0; index <= MASK; index++) {
            VALUES[index] = index * 7 + 3 + seed;
            for (int column = 0; column <= MASK; column++) {
                GRID[index][column] = index + column + seed;
            }
        }
        int captured = 5 + seed;
        Offset offset = new Offset(9 + seed);
        Operation[] operations = {value -> value * 3, value -> value + captured, offset::add};
        // The rounds repeat, each after a pause long enough for a serial monitor started after the upload to attach.
        for (int round = 1; ; round++) {
            Thread.sleep(5_000);
            Serial.println("Object model benchmark round " + round);
            for (int kernel = 0; kernel < 8; kernel++) {
                int fastest = Integer.MAX_VALUE;
                int check = 0;
                for (int run = 0; run < RUNS; run++) {
                    iterations = ITERATIONS;
                    int start = clock.micros();
                    check = run(kernel, operations);
                    fastest = Math.min(fastest, clock.micros() - start);
                }
                Serial.println(name(kernel) + " ops=" + ITERATIONS + " best=" + fastest + "us ns/op="
                        + (int) ((long) fastest * 1000 / ITERATIONS) + " check=" + check);
            }
        }
    }

    private static int run(int kernel, Operation[] operations) {
        return switch (kernel) {
            case 0 -> interfaceCalls(SAME);
            case 1 -> interfaceCalls(MIXED);
            case 2 -> virtualCalls();
            case 3 -> lambdaCalls(operations);
            case 4 -> instanceOfChecks();
            case 5 -> gridSum();
            case 6 -> exceptions();
            default -> tryWithoutThrow();
        };
    }

    private static String name(int kernel) {
        return switch (kernel) {
            case 0 -> "interface-1-impl";
            case 1 -> "interface-3-impls";
            case 2 -> "virtual-call";
            case 3 -> "lambda-call";
            case 4 -> "instanceof";
            case 5 -> "grid-2d";
            case 6 -> "throw-catch";
            default -> "try-no-throw";
        };
    }

    private static int interfaceCalls(Shape[] shapes) {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            sum += shapes[index % 3].area(VALUES[index & MASK]);
        }
        return sum;
    }

    private static int virtualCalls() {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            sum += COUNTER.apply(VALUES[index & MASK]);
        }
        return sum;
    }

    private static int lambdaCalls(Operation[] operations) {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            sum += operations[index % 3].apply(VALUES[index & MASK]);
        }
        return sum;
    }

    private static int instanceOfChecks() {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            Shape shape = MIXED[index % 3];
            if (shape instanceof Square square) {
                sum += square.area(2);
            } else if (shape instanceof Triangle) {
                sum += VALUES[index & MASK];
            } else {
                sum -= 1;
            }
        }
        return sum;
    }

    private static int gridSum() {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            int[] row = GRID[index & MASK];
            sum += row[(index >> 4) & MASK] + GRID[(index >> 2) & MASK][index & MASK];
        }
        return sum;
    }

    private static int exceptions() {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            try {
                sum += deep(3, VALUES[index & MASK]);
            } catch (Miss e) {
                sum -= 1;
            }
        }
        return sum;
    }

    private static int deep(int depth, int value) {
        if (depth == 0) {
            if ((value & 1) == 0) {
                throw new Miss();
            }
            return value;
        }
        return deep(depth - 1, value) + 1;
    }

    private static int tryWithoutThrow() {
        int sum = 0;
        for (int index = 0; index < iterations; index++) {
            try {
                sum += guarded(VALUES[index & MASK]);
            } catch (Miss e) {
                sum -= 1;
            }
        }
        return sum;
    }

    private static int guarded(int value) {
        if (value < 0) {
            throw new Miss();
        }
        return value + 1;
    }
}
