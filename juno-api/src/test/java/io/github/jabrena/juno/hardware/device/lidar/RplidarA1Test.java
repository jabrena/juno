package io.github.jabrena.juno.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.hardware.device.usb.FakeUsbBus;
import io.github.jabrena.juno.hardware.device.usb.UsbHostShield;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RPLIDAR A1 over a USB host")
class RplidarA1Test {
    /** CP210x SET_MHS: DTR changes, released; DTR changes, asserted. */
    private static final int DTR_RELEASED = 0x0100;
    private static final int DTR_ASSERTED = 0x0101;

    private FakeUsbBus bus;
    private RplidarA1 lidar;

    @BeforeEach
    void connectTheLidar() {
        bus = new FakeUsbBus();
        UsbHostShield usb = new UsbHostShield(bus.gpio, bus);
        usb.begin();
        lidar = new RplidarA1(new Cp210xSerial(usb));
    }

    @Test
    @DisplayName("Switches the motor with DTR, never with a PWM command")
    void shouldDriveTheMotorWithDtr() {
        lidar.begin();
        bus.vendorRequests().clear();

        assertThat(lidar.startMotor()).isTrue();
        assertThat(lidar.stopMotor()).isTrue();

        assertThat(bus.vendorRequests()).satisfiesExactly(
                request -> assertThat(request).containsExactly(0x07, DTR_RELEASED, 0),
                request -> assertThat(request).containsExactly(0x07, DTR_ASSERTED, 0));
        assertThat(bus.motorPwm).isEmpty();
    }

    @Test
    @DisplayName("Tells the series from the model byte")
    void shouldDecodeTheSeries() {
        assertThat(RplidarA1.series(0x11)).isEqualTo(RplidarA1.SERIES_A1);  // A1M1, as Slamtec's SDK names model 0x11
        assertThat(RplidarA1.series(0x18)).isEqualTo(RplidarA1.SERIES_A1);  // A1M8
        assertThat(RplidarA1.series(0x28)).isEqualTo(RplidarA1.SERIES_A2);
    }

    @Test
    @DisplayName("Speaks the A2's protocol: info, health, stop, reset")
    void shouldShareTheProtocol() {
        int[] info = new int[RplidarA1.INFO_LENGTH];

        assertThat(lidar.begin()).isTrue();
        assertThat(lidar.health()).isEqualTo(RplidarA2.HEALTH_WARNING);
        assertThat(lidar.info(info)).isTrue();
        lidar.stop();
        lidar.reset();

        assertThat(info[0]).isEqualTo(0x28);
        assertThat(bus.lidarCommands).containsExactly(0x25, 0x52, 0x50, 0x25, 0x40);
    }

    @Test
    @DisplayName("Collects a revolution and counts its nodes")
    void shouldCollectARevolution() {
        int[] scan = new int[RplidarA1.DEGREES];
        lidar.begin();
        assertThat(lidar.startScan()).isTrue();
        stream(FakeUsbBus.node(true, 0, 100));
        stream(FakeUsbBus.node(false, 90, 200));
        stream(FakeUsbBus.node(true, 1, 300));

        assertThat(lidar.poll(scan)).isTrue();
        assertThat(scan[0]).isEqualTo(100);
        assertThat(scan[90]).isEqualTo(200);
        assertThat(lidar.revolutions()).isEqualTo(1);
        assertThat(lidar.nodes()).isEqualTo(3);
        assertThat(lidar.isConnected()).isTrue();
    }

    @Test
    @DisplayName("Forces a scan with FORCE_SCAN, as RoboPeak's driver does")
    void shouldForceAScan() {
        lidar.begin();
        bus.lidarCommands.clear();

        assertThat(lidar.startForceScan()).isTrue();

        assertThat(bus.lidarCommands).containsExactly(0x25, 0x21);
    }

    private void stream(int... bytes) {
        for (int value : bytes) {
            bus.scanStream.add(value);
        }
    }
}
