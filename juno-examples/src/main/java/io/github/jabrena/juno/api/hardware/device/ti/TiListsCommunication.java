package io.github.jabrena.juno.api.hardware.device.ti;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.ti.TiLink;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.Random;

/**
 * Checks communication with a TI-84 Plus CE by sending simple sample data as {@code L1} and {@code L2}.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class})
public final class TiListsCommunication {
    private static final int SAMPLE_COUNT = 50;

    private TiListsCommunication() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);

        int[] l1 = new int[SAMPLE_COUNT];
        int[] l2 = new int[SAMPLE_COUNT];
        Random.seed(1);
        for (int i = 0; i < SAMPLE_COUNT; i++) {
            l1[i] = i + 1;
            l2[i] = Random.nextInt(10, 31);
        }

        TiLink calculator = new TiLink();
        if (!calculator.connect()) {
            Serial.print("Calculator connection failed: error ");
            Serial.println(calculator.lastError());
            return;
        }
        if (calculator.sendList(1, l1, SAMPLE_COUNT, 0)
                && calculator.sendList(2, l2, SAMPLE_COUNT, 0)) {
            Serial.println("Sent L1=1..50 and L2=random(10..30)");
        } else {
            Serial.print("List transfer failed: error ");
            Serial.println(calculator.lastError());
        }
    }
}
