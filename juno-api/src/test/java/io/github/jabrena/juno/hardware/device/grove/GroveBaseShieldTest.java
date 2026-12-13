package io.github.jabrena.juno.hardware.device.grove;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.serial.Uart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Grove base shield socket mapping")
class GroveBaseShieldTest {

    @Test
    @DisplayName("Maps the Grove sockets to UNO pins")
    void shouldMapTheGroveSocketsToUnoPins() {
        Gpio pins = pins();
        GroveBaseShield shield = new GroveBaseShield(pins, mock(I2c.class), mock(Uart.class));
        // When & Then
        assertThat(new int[] {
                shield.getA0(),
                shield.getD2(),
                shield.getD8(),
                shield.getUartRx(),
                shield.getI2cScl()})
            .containsExactly(
                    pins.analogPin("A0"), pins.digitalPin("D2"), pins.digitalPin("D8"),
                    pins.digitalPin("D0"), pins.analogPin("A5"));
    }

    @Test
    @DisplayName("Returns the I2C bus behind the I2C sockets, the same instance on every call")
    void shouldReturnTheI2cSocketsBus() {
        // Given
        I2c i2c = mock(I2c.class);
        GroveBaseShield shield = new GroveBaseShield(pins(), i2c, mock(Uart.class));

        // When & Then
        assertThat(shield.getI2c()).isSameAs(i2c).isSameAs(shield.getI2c());
    }

    @Test
    @DisplayName("Returns the serial port behind the UART socket, the same instance on every call")
    void shouldReturnTheUartSocketsSerialPort() {
        // Given
        Uart uart = mock(Uart.class);
        GroveBaseShield shield = new GroveBaseShield(pins(), mock(I2c.class), uart);

        // When & Then
        assertThat(shield.getUart()).isSameAs(uart).isSameAs(shield.getUart());
    }

    private static Gpio pins() {
        Gpio pins = mock(Gpio.class);
        when(pins.digitalPin(anyString())).thenAnswer(invocation -> Integer.parseInt(
                invocation.<String>getArgument(0).substring(1)));
        when(pins.analogPin(anyString())).thenAnswer(invocation -> 14 + Integer.parseInt(
                invocation.<String>getArgument(0).substring(1)));
        return pins;
    }
}
