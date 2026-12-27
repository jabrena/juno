package io.github.jabrena.juno.hardware.audio;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeMicrophone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("MCU.getMicrophones")
class MicrophoneTest {

    private final Microphone[] boardMicrophones = MCU.getMicrophones();

    @AfterEach
    void restoreBoardMicrophones() {
        NativeMicrophone.setMicrophones(boardMicrophones);
    }

    @Test
    @DisplayName("A board with one microphone hands it out at index 0, in the same array every call")
    void shouldHandOutTheOnlyMicrophoneAtIndexZero() {
        // When & Then
        assertThat(MCU.getMicrophones()).hasSize(1).doesNotContainNull();
        assertThat(MCU.getMicrophones()).isSameAs(MCU.getMicrophones());
    }

    @Test
    @DisplayName("A board with two microphones hands out the left one at index 0 and the right one at index 1")
    void shouldHandOutLeftThenRight() {
        // Given
        Microphone left = mock(Microphone.class);
        Microphone right = mock(Microphone.class);

        // When
        NativeMicrophone.setMicrophones(new Microphone[] {left, right});

        // Then
        assertThat(MCU.getMicrophones()).containsExactly(left, right);
    }
}
