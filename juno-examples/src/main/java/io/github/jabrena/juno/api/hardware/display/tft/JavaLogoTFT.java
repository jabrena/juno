package io.github.jabrena.juno.api.hardware.display.tft;

import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.image.Drawable;
import io.github.jabrena.juno.util.image.JavaLogoImage;

/**
 * Shows the Java logo centered on the ELEGOO 2.8" TFT touch screen shield. The image is a palette of RGB565 colors
 * and run-length rows ({@link JavaLogoImage}), so it is drawn once from flash onto a white screen and nothing is
 * allocated afterwards.
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.display.tft.JavaLogoTFT -Djuno.board=arduino-uno-r4-wifi
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.1.0
 */
public final class JavaLogoTFT {

    public static void main(String[] args) {
        TftTouchShield tft = new TftTouchShield();
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);

        tft.setRotation(TftTouchShield.PORTRAIT_FLIPPED);
        tft.fillScreen(TftTouchShield.WHITE);
        Drawable logo = new JavaLogoImage(tft);
        logo.draw();
        Serial.println("Java logo drawn");

        while (true) {
            Delay.millis(1000);
        }
    }
}
