package io.github.jabrena.juno.remote.mouldking;

import io.github.jabrena.juno.hardware.net.BluetoothLe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A Mould King port driven as a {@link io.github.jabrena.juno.robotics.DCMotor}, read back from the remote. */
@DisplayName("Mould King 4.0 motor")
class MKMotorTest {
    private RemoteMouldKing40 remote;
    private MKMotor motor;

    @BeforeEach
    void setUp() {
        BluetoothLe radio = mock(BluetoothLe.class);
        when(radio.advertise(any(), anyInt())).thenReturn(true);
        remote = new RemoteMouldKing40(radio, 0x4A55);
        motor = new MKMotor(remote, MKChannel.CHANNEL_2, MKPort.A);
    }

    @Test
    @DisplayName("A motor sends its speed to its channel and port only")
    void shouldSendItsSpeedToItsPort() {
        // When
        motor.setSpeed(3);

        // Then
        assertThat(remote.getSpeed(MKChannel.CHANNEL_2, MKPort.A)).isEqualTo(3);
        assertThat(remote.getSpeed(MKChannel.CHANNEL_1, MKPort.A)).isZero();
        assertThat(remote.getSpeed(MKChannel.CHANNEL_2, MKPort.B)).isZero();
        assertThat(motor.isMoving()).isTrue();
    }

    @Test
    @DisplayName("Forward at full power sends speed 7 and backward sends speed -7")
    void shouldDriveForwardAndBackwardAtFullPower() {
        // When
        motor.forward();

        // Then
        assertThat(motor.getSpeed()).isEqualTo(7);

        // When
        motor.backward();

        // Then
        assertThat(motor.getSpeed()).isEqualTo(-7);
    }

    @Test
    @DisplayName("Power is scaled onto the seven speed steps when the motor drives")
    void shouldScalePowerOntoTheSpeedSteps() {
        // Given
        motor.setPower(50);

        // When
        motor.forward();

        // Then
        assertThat(motor.getSpeed()).isEqualTo(4);

        // When
        motor.setPower(25);

        // Then
        assertThat(motor.getSpeed()).isEqualTo(2);
    }

    @Test
    @DisplayName("Power is clamped to 0..100 and read back")
    void shouldClampPowerAndReadItBack() {
        // When
        motor.setPower(250);

        // Then
        assertThat(motor.getPower()).isEqualTo(100);

        // When
        motor.setPower(-5);

        // Then
        assertThat(motor.getPower()).isZero();
    }

    @Test
    @DisplayName("Changing power while moving applies the new speed immediately")
    void shouldApplyPowerChangesWhileMoving() {
        // Given
        motor.forward();

        // When
        motor.setPower(50);

        // Then
        assertThat(motor.getPower()).isEqualTo(50);
        assertThat(motor.getSpeed()).isEqualTo(4);
    }

    @Test
    @DisplayName("Stops, and floats the same way, since the protocol has no brake")
    void shouldStopAndFloatAlike() {
        // Given
        motor.forward();

        // When
        motor.stop();

        // Then
        assertThat(motor.getSpeed()).isZero();
        assertThat(motor.isMoving()).isFalse();

        // When
        motor.backward();
        motor.flt();

        // Then
        assertThat(motor.getSpeed()).isZero();
        assertThat(motor.isMoving()).isFalse();
    }

    @Test
    @DisplayName("Sets a raw speed step directly and clamps it to the protocol range")
    void shouldSetTheSpeedStepDirectly() {
        // Given
        MKMotor steering = new MKMotor(remote, MKChannel.CHANNEL_2, MKPort.D);

        // When
        steering.setSpeed(-9);

        // Then
        assertThat(steering.getSpeed()).isEqualTo(-7);
        assertThat(steering.isMoving()).isTrue();

        // When
        steering.setSpeed(0);

        // Then
        assertThat(steering.isMoving()).isFalse();
    }
}
