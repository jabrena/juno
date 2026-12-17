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
import static org.mockito.Mockito.when;

@DisplayName("Chain Captain BMI270")
class M5Bmi270ImuTest {
    private static final int ADDRESS = 0x68;
    /** One g at +/-8 g full scale. */
    private static final int ONE_G = 4096;

    private I2c i2c;
    private Clock clock;

    @BeforeEach
    void connectTheImuToAMockedBus() {
        i2c = mock(I2c.class);
        clock = mock(Clock.class);
        when(i2c.readRegister(ADDRESS, 0x00)).thenReturn(0x24);
    }

    @Test
    @DisplayName("Finds the chip at its secondary address")
    void shouldFindTheSecondaryAddress() {
        when(i2c.readRegister(ADDRESS, 0x00)).thenReturn(0);
        when(i2c.readRegister(0x69, 0x00)).thenReturn(0x24);
        when(i2c.readRegister16(0x69, 0x10)).thenReturn(-ONE_G & 0xFFFF);

        assertThat(new M5Bmi270Imu(i2c, clock).getZAccel()).isEqualTo(9);
    }

    @Test
    @DisplayName("Fails when no BMI270 answers")
    void shouldRejectAMissingChip() {
        when(i2c.readRegister(ADDRESS, 0x00)).thenReturn(-1);

        assertThatThrownBy(() -> new M5Bmi270Imu(i2c, clock)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Turns chip axes into the board frame: X = -chip Y, Y = -chip X, Z = -chip Z")
    void shouldMapAccelerationToTheBoardFrame() {
        when(i2c.readRegister16(ADDRESS, 0x0C)).thenReturn(ONE_G);
        when(i2c.readRegister16(ADDRESS, 0x0E)).thenReturn(2 * ONE_G);
        when(i2c.readRegister16(ADDRESS, 0x10)).thenReturn(-ONE_G & 0xFFFF);
        M5Bmi270Imu imu = new M5Bmi270Imu(i2c, clock);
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
        // 1638 LSB at +/-2000 dps is 99.98 degrees per second.
        when(i2c.readRegister16(ADDRESS, 0x16)).thenReturn(1638);
        M5Bmi270Imu imu = new M5Bmi270Imu(i2c, clock);

        assertThat(imu.getAngle()).isEqualTo(99);
        assertThat(imu.getAngularVelocity()).isCloseTo(99.98f, Offset.offset(0.01f));
    }

    @Test
    @DisplayName("Removes the calibrated offset, wraps negative headings and resets")
    void shouldCalibrateWrapAndReset() {
        when(i2c.readRegister16(ADDRESS, 0x16)).thenReturn(10);
        M5Bmi270Imu imu = new M5Bmi270Imu(i2c, clock);
        imu.recalibrateOffset();
        assertThat(imu.getAngularVelocity()).isZero();

        when(clock.millis()).thenReturn(1000);
        when(i2c.readRegister16(ADDRESS, 0x16)).thenReturn((10 - 1638) & 0xFFFF);
        assertThat(imu.getAngle()).isEqualTo(260);

        imu.reset();
        when(i2c.readRegister16(ADDRESS, 0x16)).thenReturn(10);
        assertThat(imu.getAngle()).isZero();
    }
}
