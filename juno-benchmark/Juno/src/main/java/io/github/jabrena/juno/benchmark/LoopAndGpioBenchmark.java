package io.github.jabrena.juno.benchmark;

import io.github.jabrena.juno.hardware.BoardModel;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.gpio.DigitalOutput;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * The loop and GPIO benchmark of <a href="https://github.com/FlintVN/ESP32-Perfomance">ESP32-Perfomance</a>, written
 * for Juno. The same workloads are in the sibling {@code C-IDF} (C on ESP-IDF), {@code MicroPython} and
 * {@code NanoFramework} (C#) folders of {@code juno-benchmark}, so one board can compare them:
 *
 * <ul>
 *   <li><b>for loop</b>: 10,000,000 iterations of a counted {@code for} loop;</li>
 *   <li><b>while loop</b>: 10,000,000 iterations of a {@code while} loop;</li>
 *   <li><b>GPIO toggle</b>: the built-in LED (on the CoreP4X, which has none, G39 of its M5-Bus) driven high and low by the CPU, four times per pass, reported as the
 *       toggle frequency (complete high-low cycles per second).</li>
 * </ul>
 *
 * <p>The original loops have empty bodies, which only an interpreter executes: an optimizing compiler (Juno's
 * optimizer, {@code clang -O2} for {@code -Djuno.backend=llvm}, or {@code gcc -O2} for the C version) removes them.
 * Each iteration therefore touches a {@code volatile} field, the same as the C version's {@code volatile} globals,
 * so every implementation runs all 10,000,000 iterations. The GPIO frequency is measured by the program itself from
 * the elapsed microseconds; an oscilloscope on the LED pin shows the same signal.
 *
 * <p>Each line is {@code <name> <count> <time><unit>}, so the README table can be filled from the serial log. The
 * rounds repeat after a pause long enough for a serial monitor started after the upload to attach.
 */
public final class LoopAndGpioBenchmark {
    private static final int ITERATIONS = 10_000_000;
    private static final int TOGGLE_PASSES = 250_000;
    private static final int TOGGLES_PER_PASS = 4;
    private static final int TOGGLE_CYCLES = TOGGLE_PASSES * TOGGLES_PER_PASS;
    /** G39 on the M5-Bus, which nothing on the board uses. */
    private static final int CORE_P4X_FREE_PIN = 39;
    private static final long MICROS_PER_SECOND = 1_000_000L;

    // volatile: the loops below must not be removed or collapsed by an optimizing code generator.
    private static volatile int sink;
    private static volatile int counter;

    private LoopAndGpioBenchmark() {
    }

    public static void main(String[] args) {
        Serial.begin(115_200);
        Clock clock = MCU.getClock();
        DigitalOutput pin = DigitalOutput.of(togglePin());
        for (int round = 1; ; round++) {
            Delay.millis(5_000);
            Serial.print("Juno loop and GPIO benchmark round ");
            Serial.println(round);

            int start = clock.millis();
            forLoop();
            report("for-loop", ITERATIONS, clock.millis() - start, "ms");

            start = clock.millis();
            whileLoop();
            report("while-loop", ITERATIONS, clock.millis() - start, "ms");

            start = clock.micros();
            toggle(pin);
            int elapsed = clock.micros() - start;
            report("gpio-toggle", TOGGLE_CYCLES, elapsed, "us");
            Serial.print("gpio-frequency ");
            Serial.print(TOGGLE_CYCLES * MICROS_PER_SECOND / Math.max(elapsed, 1));
            Serial.println("Hz");
        }
    }

    private static int togglePin() {
        return MCU.getBoardModel() == BoardModel.M5_CORE_P4X ? CORE_P4X_FREE_PIN : MCU.getGpio().getBuiltinLed();
    }

    private static void forLoop() {
        for (int i = 0; i < ITERATIONS; i++) {
            sink = i;
        }
    }

    private static void whileLoop() {
        counter = 0;
        while (counter < ITERATIONS) {
            counter++;
        }
    }

    private static void toggle(DigitalOutput pin) {
        for (int pass = 0; pass < TOGGLE_PASSES; pass++) {
            pin.high();
            pin.low();
            pin.high();
            pin.low();
            pin.high();
            pin.low();
            pin.high();
            pin.low();
        }
    }

    private static void report(String name, int count, int time, String unit) {
        Serial.print(name);
        Serial.print(' ');
        Serial.print(count);
        Serial.print(' ');
        Serial.print(time);
        Serial.println(unit);
    }
}
