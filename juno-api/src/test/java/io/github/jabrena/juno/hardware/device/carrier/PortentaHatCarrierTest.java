package io.github.jabrena.juno.hardware.device.carrier;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.internal.NativeUsbHost;
import io.github.jabrena.juno.hardware.serial.Uart;
import io.github.jabrena.juno.hardware.spi.Spi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Portenta Hat Carrier pin map")
class PortentaHatCarrierTest {

    @Test
    @DisplayName("names the display and touch lines by the Juno pins the H7 resolves them to")
    void namesTheHeaderPins() {
        Gpio pins = mock(Gpio.class);
        when(pins.digitalPin("D7")).thenReturn(7);
        when(pins.digitalPin("GPIO161")).thenReturn(161);
        when(pins.digitalPin("D5")).thenReturn(5);
        when(pins.digitalPin("D4")).thenReturn(4);

        PortentaHatCarrier carrier = new PortentaHatCarrier(pins);

        assertThat(carrier.getLcdChipSelect()).isEqualTo(7);
        assertThat(carrier.getLcdDataCommand()).isEqualTo(161);
        assertThat(carrier.getLcdReset()).isEqualTo(5);
        assertThat(carrier.getTouchChipSelect()).isEqualTo(4);
    }

    @Test
    @DisplayName("hands a HAT the carrier's own GPIO context and header SPI bus")
    void providesItsGpioAndSpi() {
        Gpio pins = mock(Gpio.class);
        Spi spi = mock(Spi.class);

        PortentaHatCarrier carrier = new PortentaHatCarrier(pins, spi);

        assertThat(carrier.getGpio()).isSameAs(pins);
        assertThat(carrier.getSpi()).isSameAs(spi);
    }

    @Test
    @DisplayName("hands out the H7's own USB host port behind the USB-A socket, the same instance every call")
    void providesItsUsbHost() {
        PortentaHatCarrier carrier = new PortentaHatCarrier(mock(Gpio.class), mock(Spi.class));

        assertThat(carrier.getUsbHost()).isSameAs(NativeUsbHost.INSTANCE).isSameAs(carrier.getUsbHost());
    }

    @Test
    @DisplayName("hands a HAT the I2C bus and serial port on its header")
    void providesItsHeaderI2cAndUart() {
        Gpio pins = mock(Gpio.class);
        I2c i2c = mock(I2c.class);
        Uart uart = mock(Uart.class);

        PortentaHatCarrier carrier = new PortentaHatCarrier(pins, null, i2c, uart);

        assertThat(carrier.getI2c()).isSameAs(i2c);
        assertThat(carrier.getUart()).isSameAs(uart);
    }
}
