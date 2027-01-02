package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Rtc;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints the CoreP4X's battery-backed clock through {@link MCU#getRtc()} once per second. The clock
 * keeps counting while the board is off.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xRtc {
    private CoreP4xRtc() {
    }

    /** Writes the clock's own time back to it, then reports it repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Rtc rtc = MCU.getRtc();
        // The board has no network to take the time from, so this only checks that the clock can be written.
        Serial.println(rtc.set(rtc.now()) ? "clock write OK" : "the clock did not take the time");
        while (true) {
            Serial.print("RTC ");
            Serial.println(rtc.now().toString());
            Delay.millis(1000);
        }
    }
}
