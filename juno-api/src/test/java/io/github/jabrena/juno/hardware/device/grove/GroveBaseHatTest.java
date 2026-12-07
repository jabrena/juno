package io.github.jabrena.juno.hardware.device.grove;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Grove Base Hat for Raspberry Pi socket mapping on the Portenta Hat Carrier")
class GroveBaseHatTest {

    @Test
    @DisplayName("Maps the digital and PWM sockets to the Portenta pins behind the carrier's header")
    void shouldMapTheGroveSocketsToPortentaPins() {
        // Given
        GroveBaseHat hat = new GroveBaseHat(pins());

        // When & Then
        assertThat(new int[] {hat.getD5(), hat.getD16(), hat.getD22(), hat.getD24(), hat.getD26(), hat.getPwm()})
            .containsExactly(13, 1, 160, 161, 0, 14);
    }

    /** The Portenta H7's resolver: {@code Dn} is Arduino pin n and {@code GPIOn} is the core's raw pin index n. */
    private static Gpio pins() {
        Gpio pins = mock(Gpio.class);
        when(pins.digitalPin(anyString())).thenAnswer(invocation -> {
            String name = invocation.getArgument(0);
            return Integer.parseInt(name.substring(name.startsWith("GPIO") ? 4 : 1));
        });
        return pins;
    }
}
