package io.github.jabrena.juno.remote.lego.poweredup;

import io.github.jabrena.juno.hardware.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("RemotePoweredUpHub over a port")
class RemotePoweredUpHubDelegationTest {
    private PoweredUpTransport port;
    private Clock time;
    private RemotePoweredUpHub hub;

    @BeforeEach
    void connectAHubToMockedHardware() {
        port = mock(PoweredUpTransport.class);
        time = mock(Clock.class);
        hub = new RemotePoweredUpHub(port, time);
    }

    @Test
    @DisplayName("Connection and status calls reach the port")
    void shouldDelegateConnectionAndStatus() {
        when(port.connect(500)).thenReturn(true);
        when(port.isConnected()).thenReturn(true);
        when(port.hubType()).thenReturn(RemotePoweredUpHub.TYPE_CITY_HUB);
        when(port.batteryPercent()).thenReturn(80);
        when(port.buttonPressed()).thenReturn(false);
        when(port.rssi()).thenReturn(-60);
        when(port.firmwareVersion()).thenReturn(0x12345678);
        when(port.hardwareVersion()).thenReturn(0x42);
        when(port.portDevice(HubPort.B.value())).thenReturn(RemotePoweredUpHub.DEVICE_MEDIUM_LINEAR_MOTOR);
        byte[] name = new byte[8];
        when(port.hubName(name, 8)).thenReturn(5);

        assertThat(hub.connect(500)).isTrue();
        assertThat(hub.isConnected()).isTrue();
        assertThat(hub.hubType()).isEqualTo(RemotePoweredUpHub.TYPE_CITY_HUB);
        assertThat(hub.batteryPercent()).isEqualTo(80);
        assertThat(hub.buttonPressed()).isFalse();
        assertThat(hub.rssi()).isEqualTo(-60);
        assertThat(hub.firmwareVersion()).isEqualTo(0x12345678);
        assertThat(hub.hardwareVersion()).isEqualTo(0x42);
        assertThat(hub.portDevice(HubPort.B)).isEqualTo(RemotePoweredUpHub.DEVICE_MEDIUM_LINEAR_MOTOR);
        assertThat(hub.hubName(name, 8)).isEqualTo(5);
    }

    @Test
    @DisplayName("Disabling a built-in sensor stops its IMU-values reports")
    void shouldDisableABuiltInSensor() {
        hub.disableSensor(BuiltInSensor.TECHNIC_GYRO);

        verify(port).disableSensor(BuiltInSensor.TECHNIC_GYRO.value(), RemotePoweredUpHub.MODE_IMU_VALUES);
    }

    @Test
    @DisplayName("Motor, LED and linked-motor commands reach the port")
    void shouldDelegateMotorLedAndLinkCommands() {
        when(port.linkMotors(0, 1)).thenReturn(7);
        when(port.readSensor(HubPort.A.value())).thenReturn(90);

        hub.getMotor(HubPort.A).drive(40);
        hub.getMotor(HubPort.A).stop();
        hub.getMotor(HubPort.A).hold();
        hub.setLedColor(HubColor.BLUE);
        hub.setLedRgb(255, 128, 0);
        int pair = hub.linkMotors(HubPort.A, HubPort.B);
        hub.setLinkedMotorPower(pair, 30, -30);
        hub.brakeLinkedMotors(pair);
        hub.unlinkMotors(pair);

        verify(port).setMotorPower(HubPort.A.value(), 40);
        verify(port).brakeMotor(HubPort.A.value());
        verify(port).holdMotor(HubPort.A.value());
        verify(port).setLedColor(HubColor.BLUE.value());
        verify(port).setLedRgb(255, 128, 0);
        verify(port).setLinkedMotorPower(7, 30, -30);
        verify(port).brakeLinkedMotors(7);
        verify(port).unlinkMotors(7);
        assertThat(pair).isEqualTo(7);
        assertThat(hub.readSensor(HubPort.A)).isEqualTo(90);
    }

    @Test
    @DisplayName("Sensor, report and shutdown calls reach the port")
    void shouldDelegateSensorReportsAndShutdown() {
        when(port.readSensorValue(HubPort.TECHNIC_GYRO.value(), 1, 2)).thenReturn(-16);
        when(port.sensorReportCount(HubPort.A.value())).thenReturn(3);
        when(port.sensorReportSize(HubPort.A.value())).thenReturn(2);

        hub.enableSensor(HubPort.A, RemotePoweredUpHub.MODE_MOTOR_POSITION);
        hub.disconnect();
        hub.switchOff();

        verify(port).enableSensor(HubPort.A.value(), RemotePoweredUpHub.MODE_MOTOR_POSITION);
        verify(port).disconnect();
        verify(port).switchOff();
        assertThat(hub.readSensorValue(HubPort.TECHNIC_GYRO, 1, 2)).isEqualTo(-16);
        assertThat(hub.sensorReportCount(HubPort.A)).isEqualTo(3);
        assertThat(hub.sensorReportSize(HubPort.A)).isEqualTo(2);
    }

    @Test
    @DisplayName("The battery's voltage scales the internal sensor reading to millivolts")
    void shouldScaleTheVoltageReadingToMillivolts() {
        when(port.sensorReportSize(HubPort.TECHNIC_VOLTAGE.value())).thenReturn(2);
        when(port.readSensorValue(HubPort.TECHNIC_VOLTAGE.value(), 0, 2)).thenReturn(2048);

        assertThat(hub.getBattery().voltageMillivolts()).isEqualTo(2048 * 9615 / 4095);
    }

    @Test
    @DisplayName("The battery never reports charging: the hub cannot tell")
    void shouldNeverReportCharging() {
        assertThat(hub.getBattery().isCharging()).isFalse();
    }
}
