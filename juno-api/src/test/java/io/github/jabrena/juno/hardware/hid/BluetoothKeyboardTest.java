package io.github.jabrena.juno.hardware.hid;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothKeyboard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("BluetoothKeyboard")
class BluetoothKeyboardTest {
    @Test
    @DisplayName("The board's Bluetooth keyboard is one shared instance")
    void shouldHandOutOneInstanceForTheBoard() {
        // When & Then
        assertThat(MCU.getBluetoothKeyboard()).isSameAs(MCU.getBluetoothKeyboard())
                .isSameAs(NativeBluetoothKeyboard.INSTANCE);
    }

    @Test
    @DisplayName("A whole-program emulator can replace the board's Bluetooth keyboard")
    void shouldHandOutTheReplacementKeyboard() {
        // Given
        BluetoothKeyboard replacement = mock(BluetoothKeyboard.class);

        // When
        NativeBluetoothKeyboard.setBluetoothKeyboard(replacement);

        // Then
        try {
            assertThat(MCU.getBluetoothKeyboard()).isSameAs(replacement);
        } finally {
            NativeBluetoothKeyboard.setBluetoothKeyboard(NativeBluetoothKeyboard.INSTANCE);
        }
    }

    @Test
    @DisplayName("Non-printing keys follow the Arduino Keyboard codes: the HID usage plus 136")
    void shouldEncodeNonPrintingKeysAsUsagePlus136() {
        // HID usages: Right Arrow 0x4F, Left Arrow 0x50, Return 0x28, F1 0x3A, Page Down 0x4E
        assertThat(BluetoothKeyboard.RIGHT_ARROW).isEqualTo(0x4F + 136);
        assertThat(BluetoothKeyboard.LEFT_ARROW).isEqualTo(0x50 + 136);
        assertThat(BluetoothKeyboard.RETURN).isEqualTo(0x28 + 136);
        assertThat(BluetoothKeyboard.F1).isEqualTo(0x3A + 136);
        assertThat(BluetoothKeyboard.PAGE_DOWN).isEqualTo(0x4E + 136);
    }
}
