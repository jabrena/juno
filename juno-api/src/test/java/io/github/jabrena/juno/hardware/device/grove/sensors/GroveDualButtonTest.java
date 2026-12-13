package io.github.jabrena.juno.hardware.device.grove.sensors;

import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Grove Dual Button")
class GroveDualButtonTest {
    private static final int PULLUP = 7;
    private static final int BUTTON1 = 13;
    private static final int BUTTON2 = 3;

    @Test
    @DisplayName("Configures both signal wires as inputs with pull-ups")
    void shouldConfigureBothPinsWithPullups() {
        // Given
        Gpio gpio = gpio();

        // When
        new GroveDualButton(gpio, BUTTON1, BUTTON2);

        // Then
        verify(gpio).pinMode(BUTTON1, PULLUP);
        verify(gpio).pinMode(BUTTON2, PULLUP);
    }

    @Test
    @DisplayName("Reads a LOW wire as a pressed button")
    void shouldReadLowAsPressed() {
        // Given
        Gpio gpio = gpio();
        when(gpio.digitalRead(BUTTON1)).thenReturn(false);
        when(gpio.digitalRead(BUTTON2)).thenReturn(true);
        GroveDualButton buttons = new GroveDualButton(gpio, BUTTON1, BUTTON2);

        // When & Then
        assertThat(buttons.getButton1().isPressed()).isTrue();
        assertThat(buttons.getButton2().isPressed()).isFalse();
    }

    @Test
    @DisplayName("Hands out the same two buttons on every call")
    void shouldHandOutTheSameButtons() {
        // Given
        GroveDualButton buttons = new GroveDualButton(gpio(), BUTTON1, BUTTON2);

        // When & Then
        assertThat(buttons.getButton1()).isSameAs(buttons.getButton1());
        assertThat(buttons.getButton2()).isSameAs(buttons.getButton2()).isNotSameAs(buttons.getButton1());
    }

    @Test
    @DisplayName("Reports a press once, however long the button is held")
    void shouldReportEachPressOnce() {
        // Given
        Gpio gpio = gpio();
        when(gpio.digitalRead(BUTTON1)).thenReturn(true, false, false, true, false);
        Button button1 = new GroveDualButton(gpio, BUTTON1, BUTTON2).getButton1();

        // When & Then
        assertThat(button1.wasPressed()).isFalse();
        assertThat(button1.wasPressed()).isTrue();
        assertThat(button1.wasPressed()).isFalse();
        assertThat(button1.wasPressed()).isFalse();
        assertThat(button1.wasPressed()).isTrue();
    }

    @Test
    @DisplayName("Samples button 1 then button 2 as 1 for pressed and 0 for released")
    void shouldSampleBothButtons() {
        // Given
        Gpio gpio = gpio();
        when(gpio.digitalRead(BUTTON1)).thenReturn(true);
        when(gpio.digitalRead(BUTTON2)).thenReturn(false);
        GroveDualButton buttons = new GroveDualButton(gpio, BUTTON1, BUTTON2);
        float[] sample = new float[1 + buttons.sampleSize()];

        // When
        buttons.fetchSample(sample, 1);

        // Then
        assertThat(sample).containsExactly(0f, 0f, 1f);
    }

    private static Gpio gpio() {
        Gpio gpio = mock(Gpio.class);
        when(gpio.getInputPullup()).thenReturn(PULLUP);
        return gpio;
    }
}
