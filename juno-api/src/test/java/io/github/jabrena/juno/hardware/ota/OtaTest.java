package io.github.jabrena.juno.hardware.ota;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeOta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("Ota")
class OtaTest {
    @Test
    @DisplayName("The board's OTA updater is one shared instance")
    void shouldHandOutOneInstanceForTheBoard() {
        // When & Then
        assertThat(MCU.getOta()).isSameAs(MCU.getOta()).isSameAs(NativeOta.INSTANCE);
    }

    @Test
    @DisplayName("A whole-program emulator can replace the board's OTA updater")
    void shouldHandOutTheReplacementUpdater() {
        // Given
        Ota replacement = mock(Ota.class);

        // When
        NativeOta.setOta(replacement);

        // Then
        try {
            assertThat(MCU.getOta()).isSameAs(replacement);
        } finally {
            NativeOta.setOta(NativeOta.INSTANCE);
        }
    }

    @Test
    @DisplayName("Success is zero and every error code is distinct and negative")
    void shouldKeepErrorCodesDistinctAndNegative() {
        // When & Then
        assertThat(Ota.OK).isZero();
        assertThat(List.of(Ota.ERROR_SIZE, Ota.ERROR_NOT_STARTED, Ota.ERROR_WRITE, Ota.ERROR_CHECKSUM,
                Ota.ERROR_IMAGE)).doesNotHaveDuplicates().allMatch(code -> code < 0);
    }
}
