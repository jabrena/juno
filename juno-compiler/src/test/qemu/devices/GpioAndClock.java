package demo;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/** The harness's own devices: a pin reads back what was written to it, and the clock measures elapsed time. */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class})
public final class GpioAndClock {
    private static void check(String name, boolean ok) {
        Serial.print(name);
        Serial.println(ok ? ": ok" : ": FAILED");
    }

    private static boolean within(int value, int low, int high) {
        return value >= low && value <= high;
    }

    public static void main(String[] args) {
        Gpio gpio = MCU.getGpio();
        gpio.pinMode(7, gpio.getOutput());
        gpio.digitalWrite(7, true);
        check("high", gpio.digitalRead(7));
        gpio.digitalWrite(7, false);
        check("low", !gpio.digitalRead(7));
        gpio.pinMode(8, gpio.getInputPullup());
        check("pull-up", gpio.digitalRead(8));
        gpio.pinMode(9, gpio.getInput());
        check("input", !gpio.digitalRead(9));

        Clock clock = MCU.getClock();
        int micros = clock.micros();
        int millis = clock.millis();
        Delay.millis(50);
        check("50 ms in micros", within(clock.micros() - micros, 50_000, 51_000));
        check("50 ms in millis", within(clock.millis() - millis, 50, 51));

        micros = clock.micros();
        Delay.micros(300);
        check("300 us", within(clock.micros() - micros, 300, 330));

        // Work takes time too, and twice the work takes about twice the time.
        int once = busy(clock, 20_000);
        int twice = busy(clock, 40_000);
        check("work takes time", once > 100);
        check("twice the work", within(twice, once * 18 / 10, once * 22 / 10));
    }

    private static int busy(Clock clock, int iterations) {
        int start = clock.micros();
        int value = 1;
        for (int i = 0; i < iterations; i++) {
            value = value * 31 + i;
        }
        int elapsed = clock.micros() - start;
        if (value == 0) {
            Serial.println("unexpected zero");
        }
        return elapsed;
    }
}
