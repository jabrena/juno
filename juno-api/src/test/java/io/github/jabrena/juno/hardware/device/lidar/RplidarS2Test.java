package io.github.jabrena.juno.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.hardware.device.usb.FakeUsbBus;
import io.github.jabrena.juno.hardware.device.usb.UsbHostShield;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RPLIDAR S2 over a USB host")
class RplidarS2Test {
    private static final int DENSE_MODE = 1;
    /** 31 microseconds per sample, in 1/256 microsecond: the S2's DenseBoost. */
    private static final int MICROS_Q8 = 31 * 256;

    private FakeUsbBus bus;
    private RplidarS2 lidar;
    private final List<int[]> requests = new ArrayList<>();
    private final List<Integer> pending = new ArrayList<>();
    private boolean answers = true;
    private int typicalMode = DENSE_MODE;
    private int denseAnswerType = RplidarS2.ANSWER_DENSE_CAPSULE;

    @BeforeEach
    void connectTheLidar() {
        bus = new FakeUsbBus();
        bus.bulkOutByte = this::lidarByte;
        UsbHostShield usb = new UsbHostShield(bus.gpio, bus);
        usb.begin();
        lidar = new RplidarS2(new Cp210xSerial(usb));
    }

    @Test
    @DisplayName("Opens the adapter at 1,000,000 baud and stops any running scan")
    void shouldBegin() {
        assertThat(lidar.begin()).isTrue();

        assertThat(bus.vendorRequests()).anySatisfy(request ->
                assertThat(request).containsExactly(0x1E, 0, 0, 0x40, 0x42, 0x0F, 0x00));
        assertThat(requests).satisfiesExactly(request -> assertThat(request).containsExactly(0x25));
    }

    @Test
    @DisplayName("Does not begin without the adapter")
    void shouldNotBeginWithoutTheAdapter() {
        bus.connected = false;

        assertThat(lidar.begin()).isFalse();
    }

    @Test
    @DisplayName("Reads health, device info and the typical scan mode's configuration")
    void shouldReadTheConfiguration() {
        int[] info = new int[RplidarS2.INFO_LENGTH];
        lidar.begin();

        assertThat(lidar.health()).isEqualTo(RplidarS2.HEALTH_ERROR);
        assertThat(lidar.info(info)).isTrue();
        assertThat(info).containsExactly(0x71, 1, 2, 18);
        assertThat(lidar.typicalScanMode()).isEqualTo(DENSE_MODE);
        assertThat(lidar.scanModeAnswerType(DENSE_MODE)).isEqualTo(RplidarS2.ANSWER_DENSE_CAPSULE);
        assertThat(lidar.scanModeSampleRate(DENSE_MODE)).isEqualTo(32_258);
        assertThat(requests).contains(new int[] {0x84, 0x7C, 0, 0, 0}, new int[] {0x84, 0x75, 0, 0, 0, 1, 0});
    }

    @Test
    @DisplayName("Reports a lidar that does not answer")
    void shouldReportSilence() {
        int[] info = new int[RplidarS2.INFO_LENGTH];
        lidar.begin();
        answers = false;

        assertThat(lidar.health()).isEqualTo(RplidarS2.NO_ANSWER);
        assertThat(lidar.info(info)).isFalse();
        assertThat(lidar.typicalScanMode()).isEqualTo(RplidarS2.NO_ANSWER);
        assertThat(lidar.scanModeSampleRate(DENSE_MODE)).isEqualTo(RplidarS2.NO_ANSWER);
        assertThat(lidar.startScan()).isFalse();
    }

    @Test
    @DisplayName("Starts the typical DenseBoost mode with EXPRESS_SCAN")
    void shouldStartTheTypicalMode() {
        lidar.begin();

        assertThat(lidar.startScan()).isTrue();

        assertThat(lidar.answerType()).isEqualTo(RplidarS2.ANSWER_DENSE_CAPSULE);
        assertThat(requests).last().isEqualTo(new int[] {0x82, DENSE_MODE, 0, 0, 0, 0});
    }

    @Test
    @DisplayName("Falls back to the standard scan when the typical mode streams answers it cannot decode")
    void shouldFallBackToTheStandardScan() {
        denseAnswerType = 0x84;
        lidar.begin();

        assertThat(lidar.startScan()).isTrue();

        assertThat(lidar.answerType()).isEqualTo(RplidarS2.ANSWER_MEASUREMENT);
        assertThat(requests).last().isEqualTo(new int[] {0x20});
    }

    @Test
    @DisplayName("Rejects a scan acknowledged with an answer type it cannot decode")
    void shouldRejectAnUnknownAnswerType() {
        denseAnswerType = 0x84;
        lidar.begin();

        assertThat(lidar.startScan(DENSE_MODE)).isFalse();
    }

    @Test
    @DisplayName("Decodes dense capsules into revolutions of the nearest return per degree")
    void shouldCollectDenseRevolutions() {
        int[] scan = new int[RplidarS2.DEGREES];
        lidar.begin();
        lidar.startScan();

        stream(0x12, 0x34);
        for (int capsule = 0; capsule < 9; capsule++) {
            stream(capsule(capsule % 4 * 90, 1000 + capsule));
        }
        assertThat(lidar.poll(scan)).isFalse();

        stream(capsule(90, 2000));
        assertThat(lidar.poll(scan)).isTrue();
        assertThat(scan[0]).isEqualTo(1004);
        assertThat(scan[90]).isEqualTo(1005);
        assertThat(scan[180]).isEqualTo(1006);
        assertThat(scan[270]).isEqualTo(1007);
        assertThat(scan[1]).isZero();
        assertThat(lidar.revolutions()).isEqualTo(1);
        assertThat(lidar.nodes()).isEqualTo(9 * 40);
        assertThat(lidar.checksumErrors()).isZero();
    }

    @Test
    @DisplayName("Drops a capsule whose checksum does not match and finds the next one")
    void shouldDropACorruptCapsule() {
        int[] scan = new int[RplidarS2.DEGREES];
        lidar.begin();
        lidar.startScan();
        int[] corrupt = capsule(0, 500);
        corrupt[10] = corrupt[10] ^ 0x01;

        stream(corrupt);
        stream(capsule(0, 600));
        stream(capsule(90, 700));
        lidar.poll(scan);

        assertThat(lidar.checksumErrors()).isEqualTo(1);
        assertThat(lidar.nodes()).isEqualTo(40);
    }

    @Test
    @DisplayName("Collects legacy nodes in the standard scan mode")
    void shouldCollectStandardRevolutions() {
        int[] scan = new int[RplidarS2.DEGREES];
        lidar.begin();
        assertThat(lidar.startScan(RplidarS2.STANDARD_SCAN_MODE)).isTrue();

        stream(0xFF);
        stream(FakeUsbBus.node(true, 0, 100));
        stream(FakeUsbBus.node(false, 90, 200));
        stream(FakeUsbBus.node(false, 90, 150));
        stream(FakeUsbBus.node(true, 1, 500));

        assertThat(lidar.poll(scan)).isTrue();
        assertThat(scan[0]).isEqualTo(100);
        assertThat(scan[90]).isEqualTo(150);
        assertThat(scan[1]).isZero();
        assertThat(lidar.revolutions()).isEqualTo(1);
        assertThat(lidar.poll(scan)).isFalse();
    }

    @Test
    @DisplayName("Reports the adapter lost once a transfer fails")
    void shouldNoticeALostAdapter() {
        int[] scan = new int[RplidarS2.DEGREES];
        lidar.begin();
        bus.deadController = true;

        assertThat(lidar.poll(scan)).isFalse();
        assertThat(lidar.isConnected()).isFalse();
    }

    @Test
    @DisplayName("Sends STOP and RESET")
    void shouldStopAndReset() {
        lidar.begin();

        lidar.stop();
        lidar.reset();

        assertThat(requests).extracting(request -> request[0]).containsExactly(0x25, 0x25, 0x40);
    }

    /** One dense capsule starting at {@code degrees}, every cabin at {@code millimetres}, with a valid checksum. */
    private static int[] capsule(int degrees, int millimetres) {
        int[] bytes = new int[84];
        int angle = degrees * 64;
        bytes[2] = angle & 0xFF;
        bytes[3] = (angle >> 8) & 0xFF;
        for (int cabin = 0; cabin < 40; cabin++) {
            bytes[4 + cabin * 2] = millimetres & 0xFF;
            bytes[5 + cabin * 2] = (millimetres >> 8) & 0xFF;
        }
        int checksum = 0;
        for (int i = 2; i < 84; i++) {
            checksum = checksum ^ bytes[i];
        }
        bytes[0] = 0xA0 | (checksum & 0x0F);
        bytes[1] = 0x50 | (checksum >> 4);
        return bytes;
    }

    private void stream(int... bytes) {
        for (int value : bytes) {
            bus.scanStream.add(value);
        }
    }

    /** A minimal S2 on the bridge's UART: records each request (command, then payload) and answers it. */
    private void lidarByte(int value) {
        pending.add(value);
        if (pending.getFirst() != 0xA5) {
            pending.removeFirst();
            return;
        }
        if (pending.size() < 2) {
            return;
        }
        int command = pending.get(1);
        int length = 0;
        if ((command & 0x80) != 0) {
            if (pending.size() < 3) {
                return;
            }
            length = pending.get(2);
            if (pending.size() < 4 + length) {
                return;
            }
        }
        int[] request = new int[1 + length];
        request[0] = command;
        for (int i = 0; i < length; i++) {
            request[1 + i] = pending.get(3 + i);
        }
        pending.clear();
        requests.add(request);
        if (answers) {
            answer(request);
        }
    }

    private void answer(int[] request) {
        switch (request[0]) {
            case 0x52 -> bus.receive(0xA5, 0x5A, 0x03, 0, 0, 0, 0x06, 2, 0, 0);
            case 0x50 -> bus.receive(0xA5, 0x5A, 0x14, 0, 0, 0, 0x04, 0x71, 2, 1, 18,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            case 0x84 -> configuration(request[1]);
            case 0x82 -> bus.receive(0xA5, 0x5A, 0x54, 0, 0, 0x40, denseAnswerType);
            case 0x20 -> bus.receive(0xA5, 0x5A, 0x05, 0, 0, 0x40, 0x81);
            default -> {
                // STOP, RESET: no response
            }
        }
    }

    private void configuration(int key) {
        switch (key) {
            case 0x7C -> bus.receive(0xA5, 0x5A, 6, 0, 0, 0, 0x20, key, 0, 0, 0, typicalMode, 0);
            case 0x75 -> bus.receive(0xA5, 0x5A, 5, 0, 0, 0, 0x20, key, 0, 0, 0, denseAnswerType);
            case 0x71 -> bus.receive(0xA5, 0x5A, 8, 0, 0, 0, 0x20, key, 0, 0, 0,
                    MICROS_Q8 & 0xFF, MICROS_Q8 >> 8, 0, 0);
            default -> bus.receive(0xA5, 0x5A, 4, 0, 0, 0, 0x20, 0, 0, 0, 0);
        }
    }
}
