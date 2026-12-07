package io.github.jabrena.juno.hardware.device.grove;

import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.serial.Uart;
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
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier(pins(), null, mock(I2c.class), mock(Uart.class)));

        // When & Then
        assertThat(new int[] {hat.getD5(), hat.getD16(), hat.getD22(), hat.getD24(), hat.getD26(), hat.getPwm()})
            .containsExactly(13, 1, 160, 161, 0, 14);
    }

    @Test
    @DisplayName("Maps each socket's second wire for two-signal modules")
    void shouldMapTheSocketsSecondWires() {
        // Given
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier(pins(), null, mock(I2c.class), mock(Uart.class)));

        // When & Then
        assertThat(new int[] {hat.getD6(), hat.getD23(), hat.getD25(), hat.getD13()}).containsExactly(3, 159, 5, 2);
    }

    @Test
    @DisplayName("Hands drivers the I2C bus and serial port behind the hat's I2C and UART sockets")
    void shouldProvideTheI2cAndUartSockets() {
        // Given
        I2c bus = mock(I2c.class);
        Uart port = mock(Uart.class);

        // When
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier(pins(), null, bus, port));

        // Then
        assertThat(hat.getI2c()).isSameAs(bus);
        assertThat(hat.getUart()).isSameAs(port);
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
