package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.robotics.Gyroscope;

/**
 * The board's onboard gyroscope, behind {@code MCU.getGyroscope()}. The board is asked here rather than passed in, so the
 * switch is decided when the program is linked and only the chosen driver reaches the generated program; a board
 * without one is rejected when the program is built.
 */
public final class NativeGyroscope {
    private NativeGyroscope() {
    }

    /** The gyroscope of the board the program was built for: on the Chain Captain, its BMI270. */
    public static Gyroscope gyroscope() {
        return switch (MCU.getBoardModel()) {
            case M5_CHAIN_CAPTAIN -> M5Bmi270Imu.imu();
            default -> throw new IllegalStateException("This board has no onboard gyroscope");
        };
    }
}
