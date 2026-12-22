package io.github.jabrena.juno.remote.mouldking;

import io.github.jabrena.juno.hardware.net.BluetoothLe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The Mould King 4.0 advertisements, checked against the test vectors of J0EK3R's bluetooth-protocols (MouldKing/MK4.0,
 * from BrickController2's CryptTools tests) for app id {@code 7B A7}: the manufacturer data is Mould King's company
 * identifier {@code F0 FF} followed by the 24 frame bytes.
 */
@DisplayName("Mould King 4.0 over BLE advertising")
class RemoteMouldKing40Test {
    private static final int APP_ID = 0x7BA7;
    private static final String COMPANY = "f0ff";
    private static final String CONNECT = "6db643cf7e8f471148665938d17a65e6347f131415161718";
    private static final String NEUTRAL = "6db643cf7e8f471198665930d972a23c6f56112615161718";

    private BluetoothLe radio;
    private RemoteMouldKing40 remote;

    @BeforeEach
    void setUp() {
        radio = mock(BluetoothLe.class);
        when(radio.advertise(any(), anyInt())).thenReturn(true);
        remote = new RemoteMouldKing40(radio, APP_ID);
    }

    @Test
    @DisplayName("Advertises the connect telegram as the documented frame")
    void shouldAdvertiseTheConnectTelegram() {
        // When
        boolean advertising = remote.connect();

        // Then
        assertThat(advertising).isTrue();
        assertThat(lastAdvertisement()).isEqualTo(COMPANY + CONNECT);
    }

    @Test
    @DisplayName("Advertises every port stopped as the documented neutral command")
    void shouldAdvertiseTheNeutralCommand() {
        // When
        remote.stopAll();

        // Then
        assertThat(lastAdvertisement()).isEqualTo(COMPANY + NEUTRAL);
    }

    @Test
    @DisplayName("Puts each port's speed in its nibble: A and C high, B and D low, two bytes per channel")
    void shouldPlaceEachPortInItsNibble() {
        // When
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.A, 7);
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.D, -3);
        remote.setSpeed(MKChannel.CHANNEL_3, MKPort.B, 1);

        // Then: A=7 forward 0xF (high nibble of byte 3), D=-3 backward 0x3 (low nibble of byte 4), channel 3 B=1 0x9
        assertThat(lastAdvertisement()).isEqualTo(advertisementOf("7d7ba7f8838888898882"));
    }

    @Test
    @DisplayName("Sends full speed backward as 0x7 and the slowest as 0x1: on the module 0x1 only hums a loaded motor")
    void shouldSendFullBackwardAsSeven() {
        // When
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.A, -7);
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.D, -1);

        // Then: A=-7 0x7, D=-1 0x1
        assertThat(lastAdvertisement()).isEqualTo(advertisementOf("7d7ba778818888888882"));
    }

    @Test
    @DisplayName("Clamps the speed to seven steps each way")
    void shouldClampTheSpeed() {
        // When
        remote.setSpeed(MKChannel.CHANNEL_2, MKPort.C, 12);
        remote.setSpeed(MKChannel.CHANNEL_2, MKPort.D, -12);

        // Then
        assertThat(remote.getSpeed(MKChannel.CHANNEL_2, MKPort.C)).isEqualTo(RemoteMouldKing40.MAX_SPEED);
        assertThat(remote.getSpeed(MKChannel.CHANNEL_2, MKPort.D)).isEqualTo(-RemoteMouldKing40.MAX_SPEED);
    }

    @Test
    @DisplayName("Stops one channel's ports and leaves the other channels alone")
    void shouldStopOneChannelOnly() {
        // Given
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.A, 5);
        remote.setSpeed(MKChannel.CHANNEL_2, MKPort.B, -2);

        // When
        remote.stop(MKChannel.CHANNEL_1);

        // Then
        assertThat(remote.getSpeed(MKChannel.CHANNEL_1, MKPort.A)).isZero();
        assertThat(remote.getSpeed(MKChannel.CHANNEL_2, MKPort.B)).isEqualTo(-2);
        // Channel 1 all stopped (0x88 0x88), channel 2 B=-2 backward 0x2 (low nibble of byte 5)
        assertThat(lastAdvertisement()).isEqualTo(advertisementOf("7d7ba788888288888882"));
    }

    @Test
    @DisplayName("Disconnects by broadcasting every port stopped, then stopping the advertisement")
    void shouldStopPortsBeforeStoppingTheAdvertisement() {
        // Given
        remote.setSpeed(MKChannel.CHANNEL_1, MKPort.A, 5);

        // When
        remote.disconnect();

        // Then
        var order = inOrder(radio);
        order.verify(radio, atLeastOnce()).advertise(any(), anyInt());
        order.verify(radio).stopAdvertising();
        assertThat(lastAdvertisement()).isEqualTo(COMPANY + NEUTRAL);
    }

    private static String advertisementOf(String telegramHex) {
        byte[] expected = new byte[2 + MouldKingFrame.PAYLOAD_BYTES];
        expected[0] = (byte) 0xF0;
        expected[1] = (byte) 0xFF;
        byte[] telegram = HexFormat.of().parseHex(telegramHex);
        new MouldKingFrame().encode(telegram, telegram.length, expected, 2);
        return HexFormat.of().formatHex(expected);
    }

    private String lastAdvertisement() {
        ArgumentCaptor<byte[]> data = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Integer> length = ArgumentCaptor.forClass(Integer.class);
        verify(radio, atLeastOnce()).advertise(data.capture(), length.capture());
        assertThat(length.getValue()).isEqualTo(BluetoothLe.ADVERTISEMENT_CAPACITY);
        return HexFormat.of().formatHex(data.getValue(), 0, length.getValue());
    }
}
