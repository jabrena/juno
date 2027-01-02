package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.api.hardware.net.http.HttpFlashResource;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;

/**
 * {@link HttpFlashResource} on the CoreP4X, whose Wi-Fi comes from the Stamp-AddOn C6.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xHttpFlashResource {
    private CoreP4xHttpFlashResource() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        StampAddOnC6 addOn = new StampAddOnC6();
        while (!addOn.begin()) {
            Serial.println("no Stamp-AddOn C6");
            Delay.millis(5000);
        }
        HttpFlashResource.serve(addOn.getWifi());
    }
}
