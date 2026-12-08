package io.github.jabrena.juno.hardware.device.grove.sensors;

import io.github.jabrena.juno.hardware.i2c.I2c;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Grove AS5600 magnetic rotary position sensor")
class GroveAs5600Test {
    private static final int ADDRESS = 0x36;
    private static final int STATUS = 0x0B;
    private static final int RAW_ANGLE = 0x0C;
    private static final int ANGLE = 0x0E;

    private final I2c i2c = mock(I2c.class);
    private final GroveAs5600 sensor = new GroveAs5600(i2c);

    @Test
    @DisplayName("Reads the 12-bit angle high byte first, from the little-endian register pair")
    void shouldReadTheAngleHighByteFirst() {
        // Given: register 0x0E holds 0x0A and 0x0F holds 0xBC, which readRegister16 returns as 0xBC0A
        when(i2c.readRegister16(ADDRESS, ANGLE)).thenReturn(0xBC0A);
        when(i2c.readRegister16(ADDRESS, RAW_ANGLE)).thenReturn(0x3412);

        // When & Then
        assertThat(sensor.angle()).isEqualTo(0x0ABC);
        assertThat(sensor.rawAngle()).isEqualTo(0x0234);
    }

    @Test
    @DisplayName("Converts the angle to degrees, and reports NaN when the sensor does not answer")
    void shouldConvertTheAngleToDegrees() {
        // Given
        when(i2c.readRegister16(ADDRESS, ANGLE)).thenReturn(0x0008, -1);
        float[] sample = new float[sensor.sampleSize()];

        // When
        sensor.fetchSample(sample, 0);
        float missing = sensor.getDegrees();

        // Then
        assertThat(sample[0]).isEqualTo(180f);
        assertThat(missing).isNaN();
    }

    @Test
    @DisplayName("Reports the magnet and whether the sensor answers from the status register")
    void shouldReportTheMagnet() {
        // Given
        when(i2c.readRegister(ADDRESS, STATUS)).thenReturn(GroveAs5600.MAGNET_DETECTED, 0, -1);

        // When & Then
        assertThat(sensor.isMagnetDetected()).isTrue();
        assertThat(sensor.isMagnetDetected()).isFalse();
        assertThat(sensor.isConnected()).isFalse();
    }

    @Test
    @DisplayName("Counts degrees across full turns in both directions")
    void shouldUnwrapTheAngleAcrossTurns() {
        // Given: 4000 steps, then 100 (past zero, forwards), 2148, 4000, 100 again, then 4000 (back past zero)
        when(i2c.readRegister(ADDRESS, STATUS)).thenReturn(GroveAs5600.MAGNET_DETECTED);
        when(i2c.readRegister16(ADDRESS, RAW_ANGLE)).thenReturn(
                swap(4000), swap(100), swap(2148), swap(4000), swap(100), swap(4000));
        sensor.resetTachoCount();

        // When
        int forwards = sensor.getTachoCount();
        sensor.getTachoCount();
        sensor.getTachoCount();
        int oneTurn = sensor.getTachoCount();
        int back = sensor.getTachoCount();

        // Then: 196 steps forwards, a full turn more (4292 steps), then 196 back (4096 steps)
        assertThat(forwards).isEqualTo(17);
        assertThat(oneTurn).isEqualTo(377);
        assertThat(back).isEqualTo(360);
    }

    @Test
    @DisplayName("Starts at zero and ignores readings while no magnet is detected")
    void shouldCountOnlyWhileTheMagnetIsDetected() {
        // Given: no magnet at the start (noise at 3000), then the magnet arrives at 1000 and turns a quarter turn
        when(i2c.readRegister(ADDRESS, STATUS)).thenReturn(0, 0, GroveAs5600.MAGNET_DETECTED);
        when(i2c.readRegister16(ADDRESS, RAW_ANGLE)).thenReturn(swap(1000), swap(2024));
        sensor.resetTachoCount();

        // When
        int withoutMagnet = sensor.getTachoCount();
        int magnetArrives = sensor.getTachoCount();
        int quarterTurn = sensor.getTachoCount();

        // Then
        assertThat(withoutMagnet).isZero();
        assertThat(magnetArrives).isZero();
        assertThat(quarterTurn).isEqualTo(90);
    }

    @Test
    @DisplayName("Counts negative degrees when the magnet turns the other way")
    void shouldCountNegativeDegreesBackwards() {
        // Given: the magnet at 100, then a quarter turn back across zero to 3172
        when(i2c.readRegister(ADDRESS, STATUS)).thenReturn(GroveAs5600.MAGNET_DETECTED);
        when(i2c.readRegister16(ADDRESS, RAW_ANGLE)).thenReturn(swap(100), swap(3172));
        sensor.resetTachoCount();

        // When & Then
        assertThat(sensor.getTachoCount()).isEqualTo(-90);
    }

    /** {@code steps} as the register pair reads through {@code readRegister16}: high byte in the low position. */
    private static int swap(int steps) {
        return ((steps >>> 8) & 0xFF) | ((steps & 0xFF) << 8);
    }
}
