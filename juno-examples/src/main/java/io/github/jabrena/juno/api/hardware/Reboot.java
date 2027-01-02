package io.github.jabrena.juno.api.hardware;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Restarts the board with {@link MCU#reboot(int)}. The program counts to five, then restarts after one more second, so
 * the count starts again from 1.
 *
 * @since 0.3.0
 */
public final class Reboot {
    private Reboot() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Serial.println("Started");
        for (int count = 1; count <= 5; count++) {
            Serial.println(count);
            Delay.millis(1000);
        }
        Serial.println("Restarting in one second");
        MCU.reboot(1000);
        Serial.println("Never printed");
    }
}
