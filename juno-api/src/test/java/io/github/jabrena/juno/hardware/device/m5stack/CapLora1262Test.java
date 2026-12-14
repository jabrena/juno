package io.github.jabrena.juno.hardware.device.m5stack;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.serial.Uart;
import io.github.jabrena.juno.hardware.spi.Spi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("CapLora1262")
class CapLora1262Test {

    @Test
    @DisplayName("Starts SPI and the GPS port, then raises the expander's P0 to enable the antenna switch")
    void shouldEnableAntennaSwitch() {
        Spi spi = mock(Spi.class);
        I2c i2c = mock(I2c.class);
        Uart uart = mock(Uart.class);
        when(i2c.readRegister(0x43, 0x01)).thenReturn(0xA2);
        when(i2c.readRegister(0x43, 0x03)).thenReturn(0x00);
        when(i2c.readRegister(0x43, 0x07)).thenReturn(0xFF);
        when(i2c.readRegister(0x43, 0x05)).thenReturn(0x10);
        CapLora1262 cap = new CapLora1262(spi, mock(Gpio.class), i2c, uart);

        assertThat(cap.begin()).isTrue();

        verify(spi).begin();
        verify(uart).begin(CapLora1262.GPS_BAUD);
        verify(i2c).writeRegister(0x43, 0x03, 0x01);
        verify(i2c).writeRegister(0x43, 0x07, 0xFE);
        verify(i2c).writeRegister(0x43, 0x05, 0x11);
        assertThat(cap.getRadio()).isNotNull();
        assertThat(cap.getGps()).isNotNull();
    }

    @Test
    @DisplayName("Reports a missing expander and writes nothing to it")
    void shouldReportMissingExpander() {
        I2c i2c = mock(I2c.class);
        when(i2c.readRegister(anyInt(), anyInt())).thenReturn(-1);
        CapLora1262 cap = new CapLora1262(mock(Spi.class), mock(Gpio.class), i2c, mock(Uart.class));

        assertThat(cap.begin()).isFalse();

        verify(i2c, never()).writeRegister(anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("Skips a register the expander stops answering for")
    void shouldSkipUnreadableRegister() {
        I2c i2c = mock(I2c.class);
        when(i2c.readRegister(0x43, 0x01)).thenReturn(0xA2);
        when(i2c.readRegister(0x43, 0x03)).thenReturn(-1);
        when(i2c.readRegister(0x43, 0x07)).thenReturn(0xFF);
        when(i2c.readRegister(0x43, 0x05)).thenReturn(0x00);
        CapLora1262 cap = new CapLora1262(mock(Spi.class), mock(Gpio.class), i2c, mock(Uart.class));

        assertThat(cap.begin()).isTrue();

        verify(i2c, never()).writeRegister(0x43, 0x03, 0x01);
        verify(i2c).writeRegister(0x43, 0x05, 0x01);
    }
}
