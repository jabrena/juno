package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.power.Battery;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints the CoreP4X's battery level, voltage and charging state through {@link MCU#getBattery()} once per second. Plugging
 * or unplugging the USB cable changes the charging state.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xBattery {
    private CoreP4xBattery() {
    }

    /** Reports the battery repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Battery battery = MCU.getBattery();
        while (true) {
            Serial.print("battery ");
            Serial.print(battery.levelPercent());
            Serial.print("% ");
            Serial.print(battery.voltageMillivolts());
            Serial.print(" mV charging: ");
            Serial.println(battery.isCharging() ? "yes" : "no");
            Delay.millis(1000);
        }
    }
}
