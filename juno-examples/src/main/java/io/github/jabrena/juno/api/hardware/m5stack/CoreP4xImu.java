package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.robotics.Accelerometer;
import io.github.jabrena.juno.robotics.Gyroscope;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints the CoreP4X's onboard IMU through {@link MCU#getAccelerometer()} and {@link MCU#getGyroscope()} five times per
 * second: the acceleration on each axis, the turn rate and the heading. Lying face up, Z reads about 9 m/s2; turning the
 * board clockwise on the table makes the heading grow.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xImu {
    private CoreP4xImu() {
    }

    /** Calibrates the gyroscope while the board is still, then reports the IMU repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Accelerometer accelerometer = MCU.getAccelerometer();
        Gyroscope gyroscope = MCU.getGyroscope();
        gyroscope.recalibrateOffset();
        gyroscope.reset();
        while (true) {
            Serial.print("acc m/s2 ");
            Serial.print(accelerometer.getXAccel());
            Serial.print(' ');
            Serial.print(accelerometer.getYAccel());
            Serial.print(' ');
            Serial.print(accelerometer.getZAccel());
            Serial.print(" turn dps ");
            Serial.print(gyroscope.getAngularVelocity());
            Serial.print(" heading ");
            Serial.println(gyroscope.getAngle());
            Delay.millis(200);
        }
    }
}
