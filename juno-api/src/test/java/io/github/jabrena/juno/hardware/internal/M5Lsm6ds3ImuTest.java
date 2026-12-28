package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.time.Clock;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("CoreP4X LSM6DS3TR-C")
class M5Lsm6ds3ImuTest {
    private static final int ADDRESS = 0x6A;
    /** One g at +/-8 g full scale. */
    private static final int ONE_G = 4098;

    private I2c i2c;
    private Clock clock;

    @BeforeEach
    void connectTheImuToAMockedBus() {
        i2c = mock(I2c.class);
        clock = mock(Clock.class);
        when(i2c.readRegister(ADDRESS, 0x0F)).thenReturn(0x6A);
    }

    @Test
    @DisplayName("Finds the chip at its secondary address")
    void shouldFindTheSecondaryAddress() {
        when(i2c.readRegister(ADDRESS, 0x0F)).thenReturn(0);
        when(i2c.readRegister(0x6B, 0x0F)).thenReturn(0x6A);
        when(i2c.readRegister16(0x6B, 0x2C)).thenReturn(-ONE_G & 0xFFFF);

        assertThat(new M5Lsm6ds3Imu(i2c, clock).getZAccel()).isEqualTo(9);
    }

    @Test
    @DisplayName("Sets both sensors to 208 Hz with +/-8 g and +/-2000 degrees per second")
    void shouldConfigureTheChip() {
        new M5Lsm6ds3Imu(i2c, clock);

        verify(i2c).writeRegister(ADDRESS, 0x12, 0x44);
        verify(i2c).writeRegister(ADDRESS, 0x10, 0x5C);
        verify(i2c).writeRegister(ADDRESS, 0x11, 0x5C);
    }

    @Test
    @DisplayName("Fails when no LSM6DS3TR-C answers")
    void shouldRejectAMissingChip() {
        when(i2c.readRegister(ADDRESS, 0x0F)).thenReturn(-1);

        assertThatThrownBy(() -> new M5Lsm6ds3Imu(i2c, clock)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Turns chip axes into the board frame: X = -chip Y, Y = -chip X, Z = -chip Z")
    void shouldMapAccelerationToTheBoardFrame() {
        when(i2c.readRegister16(ADDRESS, 0x28)).thenReturn(ONE_G);
        when(i2c.readRegister16(ADDRESS, 0x2A)).thenReturn(2 * ONE_G);
        when(i2c.readRegister16(ADDRESS, 0x2C)).thenReturn(-ONE_G & 0xFFFF);
        M5Lsm6ds3Imu imu = new M5Lsm6ds3Imu(i2c, clock);
        float[] sample = new float[4];

        imu.fetchSample(sample, 1);

        assertThat(imu.sampleSize()).isEqualTo(3);
        assertThat(sample[1]).isCloseTo(-19.61f, Offset.offset(0.01f));
        assertThat(sample[2]).isCloseTo(-9.81f, Offset.offset(0.01f));
        assertThat(sample[3]).isCloseTo(9.81f, Offset.offset(0.01f));
        assertThat(imu.getXAccel()).isEqualTo(-19);
        assertThat(imu.getYAccel()).isEqualTo(-9);
    }

    @Test
    @DisplayName("Integrates a positive chip Z rate as a clockwise heading")
    void shouldIntegrateTheHeading() {
        when(clock.millis()).thenReturn(0, 1000);
        // 1429 steps of 70 millidegrees per second are 100.03 degrees per second.
        when(i2c.readRegister16(ADDRESS, 0x26)).thenReturn(1429);
        M5Lsm6ds3Imu imu = new M5Lsm6ds3Imu(i2c, clock);

        assertThat(imu.getAngle()).isEqualTo(100);
        assertThat(imu.getAngularVelocity()).isCloseTo(100.03f, Offset.offset(0.01f));
    }

    @Test
    @DisplayName("Removes the calibrated offset, wraps negative headings and resets")
    void shouldCalibrateWrapAndReset() {
        when(i2c.readRegister16(ADDRESS, 0x26)).thenReturn(10);
        M5Lsm6ds3Imu imu = new M5Lsm6ds3Imu(i2c, clock);
        imu.recalibrateOffset();
        assertThat(imu.getAngularVelocity()).isZero();

        when(clock.millis()).thenReturn(1000);
        when(i2c.readRegister16(ADDRESS, 0x26)).thenReturn((10 - 1429) & 0xFFFF);
        assertThat(imu.getAngle()).isEqualTo(259);

        imu.reset();
        when(i2c.readRegister16(ADDRESS, 0x26)).thenReturn(10);
        assertThat(imu.getAngle()).isZero();
    }
}
