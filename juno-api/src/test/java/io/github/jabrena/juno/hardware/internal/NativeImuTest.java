package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.BoardModel;
import io.github.jabrena.juno.hardware.MCU;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NativeImuTest {

    @AfterEach
    void reset() {
        NativeBoardModel.setBoardModel(BoardModel.UNO_R4_WIFI);
    }

    @Test
    @DisplayName("MCU.getAccelerometer() refuses a board without an onboard accelerometer")
    void shouldRejectAccelerometerOnABoardWithoutOne() {
        // Given
        NativeBoardModel.setBoardModel(BoardModel.UNO_R4_WIFI);

        // When & Then
        assertThatThrownBy(MCU::getAccelerometer).isInstanceOf(IllegalStateException.class)
                .hasMessage("This board has no onboard accelerometer");
    }

    @Test
    @DisplayName("MCU.getGyroscope() refuses a board without an onboard gyroscope")
    void shouldRejectGyroscopeOnABoardWithoutOne() {
        // Given
        NativeBoardModel.setBoardModel(BoardModel.NANO_ESP32);

        // When & Then
        assertThatThrownBy(MCU::getGyroscope).isInstanceOf(IllegalStateException.class)
                .hasMessage("This board has no onboard gyroscope");
    }
}
