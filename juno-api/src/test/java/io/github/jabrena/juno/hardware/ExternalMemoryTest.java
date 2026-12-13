package io.github.jabrena.juno.hardware;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ExternalMemory")
class ExternalMemoryTest {
    @Test
    @DisplayName("The static API has a fixed bounded handle capacity")
    void shouldExposeTheHandleLimit() {
        assertThat(ExternalMemory.MAX_LIVE_HANDLES).isEqualTo(16);
        assertThat(ExternalMemory.OK).isZero();
        assertThat(ExternalMemory.ERROR_INVALID_HANDLE).isNegative();
    }

    @Test
    @DisplayName("The API class is final")
    void shouldBeFinalUtilityClass() {
        assertThat(ExternalMemory.class).isFinal();
    }
}
