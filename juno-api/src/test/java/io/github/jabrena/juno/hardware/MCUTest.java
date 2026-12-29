package io.github.jabrena.juno.hardware;

import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.internal.NativeAudio;
import io.github.jabrena.juno.hardware.internal.NativeBattery;
import io.github.jabrena.juno.hardware.internal.NativeBoardModel;
import io.github.jabrena.juno.hardware.internal.NativeDisplay;
import io.github.jabrena.juno.hardware.internal.NativeKeyboard;
import io.github.jabrena.juno.hardware.internal.NativeLedMatrix;
import io.github.jabrena.juno.hardware.internal.NativeMouse;
import io.github.jabrena.juno.hardware.internal.NativeOnboardSdCard;
import io.github.jabrena.juno.hardware.internal.NativeReboot;
import io.github.jabrena.juno.hardware.internal.NativeWifi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("MCU")
class MCUTest {

    @AfterEach
    void restoreBoardSdCard() {
        NativeOnboardSdCard.setSdCard(null);
        NativeLedMatrix.setDisplay(NativeLedMatrix.INSTANCE);
    }

    @Test
    @DisplayName("MCU.getSdCard() hands out one shared onboard card, whatever board hosts the socket")
    void shouldHandOutOneOnboardSdCard() {
        // Given
        SdCard card = mock(SdCard.class);
        NativeOnboardSdCard.setSdCard(card);

        // When & Then
        assertThat(MCU.getSdCard()).isSameAs(card).isSameAs(MCU.getSdCard());
    }

    @Test
    @DisplayName("MCU.reboot() waits, then restarts the board once")
    void shouldRebootAfterTheDelay() {
        // Given
        NativeReboot.reboots = 0;
        long startedAt = System.nanoTime();

        // When
        MCU.reboot(50);

        // Then
        assertThat(NativeReboot.reboots).isEqualTo(1);
        assertThat(System.nanoTime() - startedAt).isGreaterThanOrEqualTo(45_000_000L);
    }

    @Test
    @DisplayName("MCU.reboot() rejects a negative delay without restarting")
    void shouldRejectANegativeRebootDelay() {
        // Given
        NativeReboot.reboots = 0;

        // When & Then
        assertThatThrownBy(() -> MCU.reboot(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(NativeReboot.reboots).isZero();
    }

    @Test
    @DisplayName("The board's Wi-Fi radio is one shared instance")
    void shouldHandOutOneWifiInstance() {
        assertThat(MCU.getWifi()).isSameAs(MCU.getWifi()).isSameAs(NativeWifi.INSTANCE);
    }

    @Test
    @DisplayName("The Cardputer's display is one shared instance")
    void shouldHandOutOneDisplayInstanceOnTheCardputer() {
        // Given
        BoardModel previous = NativeBoardModel.boardModel();
        NativeBoardModel.setBoardModel(BoardModel.M5_CARDPUTER);

        // When & Then
        try {
            assertThat(MCU.getDisplay()).isSameAs(MCU.getDisplay()).isSameAs(NativeDisplay.INSTANCE);
        } finally {
            NativeBoardModel.setBoardModel(previous);
        }
    }

    @Test
    @DisplayName("On the UNO R4 WiFi the display is the LED matrix, one shared instance")
    void shouldHandOutTheLedMatrixAsTheDisplayOnTheUnoR4Wifi() {
        // Given
        BoardModel previous = NativeBoardModel.boardModel();
        Display matrix = mock(Display.class);
        when(matrix.width()).thenReturn(12);
        NativeLedMatrix.setDisplay(matrix);
        NativeBoardModel.setBoardModel(BoardModel.UNO_R4_WIFI);

        // When & Then
        try {
            assertThat(MCU.getDisplay()).isSameAs(matrix).isSameAs(MCU.getDisplay());
            assertThat(MCU.getDisplay().width()).isEqualTo(12);
        } finally {
            NativeBoardModel.setBoardModel(previous);
        }
    }

    @Test
    @DisplayName("On the UNO Q the display is the LED matrix, one shared instance")
    void shouldHandOutTheLedMatrixAsTheDisplayOnTheUnoQ() {
        // Given
        BoardModel previous = NativeBoardModel.boardModel();
        Display matrix = mock(Display.class);
        when(matrix.width()).thenReturn(13);
        NativeLedMatrix.setDisplay(matrix);
        NativeBoardModel.setBoardModel(BoardModel.UNO_Q);

        // When & Then
        try {
            assertThat(MCU.getDisplay()).isSameAs(matrix).isSameAs(MCU.getDisplay());
            assertThat(MCU.getDisplay().width()).isEqualTo(13);
        } finally {
            NativeBoardModel.setBoardModel(previous);
        }
    }

    @Test
    @DisplayName("RGB channels are packed as RGB565")
    void shouldPackDisplayColorsAsRgb565() {
        assertThat(Display.color(255, 255, 255)).isEqualTo(Display.WHITE);
        assertThat(Display.color(255, 0, 0)).isEqualTo(Display.RED);
        assertThat(Display.color(0, 255, 0)).isEqualTo(Display.GREEN);
        assertThat(Display.color(0, 0, 255)).isEqualTo(Display.BLUE);
    }

    @Test
    @DisplayName("The board's keyboard is one shared instance")
    void shouldHandOutOneKeyboardInstance() {
        assertThat(MCU.getKeyboard()).isSameAs(MCU.getKeyboard()).isSameAs(NativeKeyboard.INSTANCE);
    }

    @Test
    @DisplayName("The board's USB HID mouse is one shared instance")
    void shouldHandOutOneMouseInstance() {
        assertThat(MCU.getMouse()).isSameAs(MCU.getMouse()).isSameAs(NativeMouse.INSTANCE);
    }

    @Test
    @DisplayName("The board's speaker is one shared instance")
    void shouldHandOutOneAudioInstance() {
        assertThat(MCU.getAudio()).isSameAs(MCU.getAudio()).isSameAs(NativeAudio.INSTANCE);
    }

    @Test
    @DisplayName("The board's battery is one shared instance")
    void shouldHandOutOneBatteryInstance() {
        assertThat(MCU.getBattery()).isSameAs(MCU.getBattery()).isSameAs(NativeBattery.INSTANCE);
    }
}
