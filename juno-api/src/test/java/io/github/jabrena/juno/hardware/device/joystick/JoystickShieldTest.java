package io.github.jabrena.juno.hardware.device.joystick;

import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Joystick shield")
class JoystickShieldTest {
    private static final int INPUT = 0;
    private static final int PULLUP = 7;
    private static final int PIN_X = 14;
    private static final int PIN_Y = 15;

    private Gpio gpio;

    @BeforeEach
    void startWithTheBoardPins() {
        gpio = mock(Gpio.class);
        when(gpio.getInput()).thenReturn(INPUT);
        when(gpio.getInputPullup()).thenReturn(PULLUP);
        when(gpio.analogPin("A0")).thenReturn(PIN_X);
        when(gpio.analogPin("A1")).thenReturn(PIN_Y);
        for (int pin = 2; pin <= 8; pin++) {
            when(gpio.digitalPin("D" + pin)).thenReturn(pin);
        }
    }

    static Stream<Arguments> buttons() {
        return Stream.of(
                Arguments.of("A", 2, (Function<JoystickShield, Button>) JoystickShield::getButtonA),
                Arguments.of("B", 3, (Function<JoystickShield, Button>) JoystickShield::getButtonB),
                Arguments.of("C", 4, (Function<JoystickShield, Button>) JoystickShield::getButtonC),
                Arguments.of("D", 5, (Function<JoystickShield, Button>) JoystickShield::getButtonD),
                Arguments.of("E", 6, (Function<JoystickShield, Button>) JoystickShield::getButtonE),
                Arguments.of("F", 7, (Function<JoystickShield, Button>) JoystickShield::getButtonF),
                Arguments.of("K", 8, (Function<JoystickShield, Button>) JoystickShield::getJoystickButton));
    }

    @ParameterizedTest(name = "Button {0} is on D{1} with a pull-up")
    @MethodSource("buttons")
    @DisplayName("Each button is configured as an input with pull-up on its own pin")
    void shouldConfigureEachButtonPinWithPullup(String name, int pin, Function<JoystickShield, Button> button) {
        // When
        new JoystickShield(gpio);

        // Then
        verify(gpio).pinMode(pin, PULLUP);
    }

    @ParameterizedTest(name = "Button {0} reads D{1} LOW as pressed")
    @MethodSource("buttons")
    @DisplayName("Each button reads its LOW pin as pressed")
    void shouldReadLowAsPressed(String name, int pin, Function<JoystickShield, Button> button) {
        // Given
        when(gpio.digitalRead(pin)).thenReturn(true, false);
        Button shieldButton = button.apply(new JoystickShield(gpio));

        // When & Then
        assertThat(shieldButton.isPressed()).isFalse();
        assertThat(shieldButton.isPressed()).isTrue();
    }

    @ParameterizedTest(name = "Button {0} is the same object on every call")
    @MethodSource("buttons")
    @DisplayName("Each button getter hands out the same object")
    void shouldHandOutTheSameButton(String name, int pin, Function<JoystickShield, Button> button) {
        // Given
        JoystickShield shield = new JoystickShield(gpio);

        // When & Then
        assertThat(button.apply(shield)).isSameAs(button.apply(shield));
    }

    @Test
    @DisplayName("Configures both axis pins as inputs")
    void shouldConfigureTheAxesAsInputs() {
        // When
        new JoystickShield(gpio);

        // Then
        verify(gpio).pinMode(PIN_X, INPUT);
        verify(gpio).pinMode(PIN_Y, INPUT);
    }

    @Test
    @DisplayName("Reads X from A0 and Y from A1")
    void shouldReadTheAxesFromTheirAnalogPins() {
        // Given
        when(gpio.analogRead(PIN_X)).thenReturn(1023);
        when(gpio.analogRead(PIN_Y)).thenReturn(12);
        JoystickShield shield = new JoystickShield(gpio);

        // When & Then
        assertThat(shield.readX()).isEqualTo(1023);
        assertThat(shield.readY()).isEqualTo(12);
    }

    @Test
    @DisplayName("Reports a press of button A once, however long it is held")
    void shouldReportEachPressOnce() {
        // Given
        when(gpio.digitalRead(2)).thenReturn(true, false, false, true, false);
        Button buttonA = new JoystickShield(gpio).getButtonA();

        // When & Then
        assertThat(buttonA.wasPressed()).isFalse();
        assertThat(buttonA.wasPressed()).isTrue();
        assertThat(buttonA.wasPressed()).isFalse();
        assertThat(buttonA.wasPressed()).isFalse();
        assertThat(buttonA.wasPressed()).isTrue();
    }
}
