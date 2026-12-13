package io.github.jabrena.juno.hardware.button;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.internal.NativeButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MCU.getButtons")
class ButtonTest {

    private final Button[] boardButtons = MCU.getButtons();

    @AfterEach
    void restoreBoardButtons() {
        NativeButton.setButtons(boardButtons);
    }

    @Test
    @DisplayName("A board without buttons hands out an empty array, the same one every call")
    void shouldHandOutTheSameEmptyArrayOffTheBoard() {
        // When & Then
        assertThat(MCU.getButtons()).isEmpty();
        assertThat(MCU.getButtons()).isSameAs(MCU.getButtons());
    }

    @Test
    @DisplayName("A whole-program emulator can replace the buttons a program reads")
    void shouldHandOutReplacementButtons() {
        // Given
        Button held = new FixedButton(true);
        Button released = new FixedButton(false);

        // When
        NativeButton.setButtons(new Button[] {held, released});

        // Then
        assertThat(MCU.getButtons()).containsExactly(held, released);
        assertThat(MCU.getButtons()[0].isPressed()).isTrue();
        assertThat(MCU.getButtons()[1].wasPressed()).isFalse();
    }

    private record FixedButton(boolean isPressed) implements Button {
        @Override
        public boolean wasPressed() {
            return isPressed;
        }
    }
}
