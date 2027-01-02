package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.robotics.Accelerometer;
import io.github.jabrena.juno.robotics.Gyroscope;
import io.github.jabrena.juno.util.Delay;

/**
 * Shows the Chain Captain's onboard IMU through {@link MCU#getAccelerometer()} and {@link MCU#getGyroscope()}: the
 * acceleration on each axis, the turn rate and the heading, on the display and over USB serial five times per second.
 * Lying face up, Z reads about 9 m/s2; turning the board clockwise on the table makes the heading grow.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainImu {
    private static final int TOP = 48;
    private static final int LINE_HEIGHT = 28;

    private ChainCaptainImu() {
    }

    /** Calibrates the gyroscope while the board is still, then reports the IMU repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Accelerometer accelerometer = MCU.getAccelerometer();
        Gyroscope gyroscope = MCU.getGyroscope();

        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(12, 12);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("IMU: keep still");
        gyroscope.recalibrateOffset();
        gyroscope.reset();
        display.setCursor(12, 12);
        display.print("IMU            ");
        display.setTextColor(Display.WHITE, Display.BLACK);

        while (true) {
            int x = accelerometer.getXAccel();
            int y = accelerometer.getYAccel();
            int z = accelerometer.getZAccel();
            float rate = gyroscope.getAngularVelocity();
            int heading = gyroscope.getAngle();

            row(display, 0, "ax m/s2", x);
            row(display, 1, "ay m/s2", y);
            row(display, 2, "az m/s2", z);
            row(display, 3, "turn d/s", (int) rate);
            row(display, 4, "heading", heading);

            Serial.print("acc m/s2 ");
            Serial.print(x);
            Serial.print(' ');
            Serial.print(y);
            Serial.print(' ');
            Serial.print(z);
            Serial.print(" turn dps ");
            Serial.print(rate);
            Serial.print(" heading ");
            Serial.println(heading);
            Delay.millis(200);
        }
    }

    private static void row(Display display, int index, String label, int value) {
        display.setCursor(12, TOP + index * LINE_HEIGHT);
        display.print(label);
        display.print(' ');
        display.print(value < 0 ? '-' : ' ');
        int magnitude = Math.abs(value);
        for (int divisor = 100; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + magnitude / divisor % 10));
        }
    }
}
