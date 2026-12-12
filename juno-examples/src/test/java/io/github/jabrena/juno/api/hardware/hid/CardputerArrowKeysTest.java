package io.github.jabrena.juno.api.hardware.hid;

import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Cardputer arrow keys")
class CardputerArrowKeysTest {
    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource(delimiter = '|', value = {
            ";|UP", ":|UP",
            ",|LEFT", "<|LEFT",
            ".|DOWN", ">|DOWN",
            "/|RIGHT", "?|RIGHT"
    })
    void shouldMapThePrintedArrowKeys(char key, String arrow) {
        // Given
        int expected = switch (arrow) {
            case "UP" -> BluetoothKeyboard.UP_ARROW;
            case "LEFT" -> BluetoothKeyboard.LEFT_ARROW;
            case "DOWN" -> BluetoothKeyboard.DOWN_ARROW;
            default -> BluetoothKeyboard.RIGHT_ARROW;
        };

        // When & Then
        assertThat(CardputerArrowKeys.arrowFor(key)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} maps to no arrow")
    @ValueSource(chars = {'a', 'l', '1', ' ', '\n', '\b', '\t', '`', 'k', 'm'})
    void shouldIgnoreEveryOtherKey(char key) {
        assertThat(CardputerArrowKeys.arrowFor(key)).isEqualTo(CardputerArrowKeys.NONE);
    }

    @Test
    @DisplayName("The first arrow key held decides, other keys and modifiers alone give no arrow")
    void shouldUseTheFirstHeldArrowKey() {
        // Given
        Keyboard arrowAfterLetter = keyboardHolding('a', '/');
        Keyboard letterOnly = keyboardHolding('a');
        Keyboard modifiersOnly = keyboardHolding();
        Keyboard idle = mock(Keyboard.class);

        // When & Then
        assertThat(CardputerArrowKeys.arrowFor(arrowAfterLetter)).isEqualTo(BluetoothKeyboard.RIGHT_ARROW);
        assertThat(CardputerArrowKeys.arrowFor(letterOnly)).isEqualTo(CardputerArrowKeys.NONE);
        assertThat(CardputerArrowKeys.arrowFor(modifiersOnly)).isEqualTo(CardputerArrowKeys.NONE);
        assertThat(CardputerArrowKeys.arrowFor(idle)).isEqualTo(CardputerArrowKeys.NONE);
    }

    @Test
    @DisplayName("Fn with the top-left key is esc, with or without Shift")
    void shouldRecogniseFnWithTheTopLeftKeyAsEscape() {
        assertThat(CardputerArrowKeys.isEscape(withFn(keyboardHolding('`')))).isTrue();
        assertThat(CardputerArrowKeys.isEscape(withFn(keyboardHolding('~')))).isTrue();
        assertThat(CardputerArrowKeys.isEscape(withFn(keyboardHolding(';')))).isFalse();
        assertThat(CardputerArrowKeys.isEscape(withFn(keyboardHolding()))).isFalse();
    }

    @Test
    @DisplayName("The top-left key without Fn is not esc")
    void shouldIgnoreTheTopLeftKeyWithoutFn() {
        assertThat(CardputerArrowKeys.isEscape(keyboardHolding('`'))).isFalse();
        assertThat(CardputerArrowKeys.arrowFor(keyboardHolding('`'))).isEqualTo(CardputerArrowKeys.NONE);
    }

    private static Keyboard withFn(Keyboard keyboard) {
        when(keyboard.isFnPressed()).thenReturn(true);
        return keyboard;
    }

    private static Keyboard keyboardHolding(int... keys) {
        Keyboard keyboard = mock(Keyboard.class);
        when(keyboard.isPressed()).thenReturn(true);
        when(keyboard.keyCount()).thenReturn(keys.length);
        for (int index = 0; index < keys.length; index++) {
            when(keyboard.keyAt(index)).thenReturn(keys[index]);
        }
        return keyboard;
    }
}
