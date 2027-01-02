package io.github.jabrena.juno.hardware.device.carrier;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.device.usb.UsbHost;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.internal.NativeI2cBus;
import io.github.jabrena.juno.hardware.internal.NativeSdCard;
import io.github.jabrena.juno.hardware.internal.NativeUart;
import io.github.jabrena.juno.hardware.internal.NativeUsbHost;
import io.github.jabrena.juno.hardware.serial.Uart;
import io.github.jabrena.juno.hardware.spi.Spi;
import org.jspecify.annotations.Nullable;

/**
 * Pin map for the Arduino Portenta Hat Carrier (ASX00049) with a Portenta H7 on it. The carrier's 40-pin header uses
 * the Raspberry Pi physical numbering and carries the H7's SPI bus on pins 19, 21, 23 and 24, so {@code MCU.getSpi()}
 * reaches a HAT's SPI device with no extra wiring. Pins here are the Juno names the H7 accepts:
 *
 * <ul>
 *   <li>Pin 19 MOSI, 21 MISO, 23 SCLK and 24 CE0: the SPI bus, D8, D10, D9 and D7 ({@code MCU.getSpi()}).</li>
 *   <li>Pin 18, the data/command line of a HAT display: {@link #getLcdDataCommand()}, Portenta pin PI7, which has no
 *       Arduino number and is reached through the H7 core's raw pin index 161.</li>
 *   <li>Pin 22, a display's reset: {@link #getLcdReset()}, D5.</li>
 *   <li>Pin 24, the display's chip select: {@link #getLcdChipSelect()}, D7.</li>
 *   <li>Pin 26, a touch controller's chip select: {@link #getTouchChipSelect()}, D4.</li>
 *   <li>Pins 3 (SDA) and 5 (SCL): the H7's I2C2, the core's {@code Wire2}, {@link #getI2c()}.</li>
 *   <li>Pins 8 (TX) and 10 (RX): the H7's {@code Serial3} (PJ8/PJ9), {@link #getUart()}.</li>
 * </ul>
 *
 * <p>The carrier's microSD slot is not on the header: it is the H7's SDMMC2 bus, which needs no Juno pin name, and
 * {@link #getSdCard()} is its card. Its USB-A socket is the H7's full-speed USB port in host mode, {@link #getUsbHost()},
 * so a USB device such as a RPLIDAR adapter plugs straight in while the H7's USB-C port stays the serial monitor.
 *
 * <p>Create it once, at startup, and pass it to the HAT's driver.
 *
 * @see <a href="https://docs.arduino.cc/resources/datasheets/ASX00049-datasheet.pdf">Portenta Hat Carrier datasheet</a>
 * @since 0.1.0
 */
public final class PortentaHatCarrier {
    /** The SDMMC slot is selected by its bus, not a pin; the SD runtime ignores this value on the Portenta. */
    private static final int SDMMC_NO_CHIP_SELECT = 0;
    /** The core's {@code Wire2}: the H7's I2C2 on header pins 3 and 5. */
    private static final int HEADER_I2C_BUS = 2;
    /** The core's {@code Serial3}: PJ8/PJ9 on header pins 8 and 10. */
    private static final int HEADER_UART_PORT = 3;

    private final Gpio gpio;
    private final @Nullable Spi spi;
    private final I2c i2c;
    private final Uart uart;
    private final int lcdChipSelect;
    private final int lcdDataCommand;
    private final int lcdReset;
    private final int touchChipSelect;
    private @Nullable SdCard sdCard;

    /** Creates the carrier handle on the board's own GPIO pins ({@link MCU#getGpio()}). */
    public PortentaHatCarrier() {
        this(MCU.getGpio());
    }

    /**
     * Creates the carrier handle for a board GPIO context, its header's SPI bus being the board's ({@link MCU#getSpi()}).
     * Create it once, at startup, and reuse it.
     */
    public PortentaHatCarrier(Gpio gpio) {
        this(gpio, null);
    }

    /**
     * Creates the carrier handle for {@code gpio} and the header's {@code spi} bus, its I2C and serial port being the
     * board's {@code Wire2} and {@code Serial3}.
     */
    public PortentaHatCarrier(Gpio gpio, @Nullable Spi spi) {
        this(gpio, spi, NativeI2cBus.of(HEADER_I2C_BUS), NativeUart.of(HEADER_UART_PORT));
    }

    /**
     * Creates the carrier handle for {@code gpio} and the header's {@code spi} bus, {@code i2c} bus and {@code uart}
     * port: mocked ones in a unit test.
     */
    public PortentaHatCarrier(Gpio gpio, @Nullable Spi spi, I2c i2c, Uart uart) {
        this.gpio = gpio;
        this.spi = spi;
        this.i2c = i2c;
        this.uart = uart;
        lcdChipSelect = gpio.digitalPin("D7");
        lcdDataCommand = gpio.digitalPin("GPIO161");
        lcdReset = gpio.digitalPin("D5");
        touchChipSelect = gpio.digitalPin("D4");
    }

    /**
     * The card in the carrier's own microSD slot (J7), not the H7's: the slot is on the SDMMC2 bus, so it has no chip
     * select and does not share the header's SPI bus with a HAT display. The same instance every call; its
     * {@link SdCard#begin()} mounts the card, and {@code java.io.RandomAccessFile} reads files from it.
     */
    public SdCard getSdCard() {
        SdCard card = sdCard;
        if (card == null) {
            card = NativeSdCard.sdCard(SDMMC_NO_CHIP_SELECT);
            sdCard = card;
        }
        return card;
    }

    /**
     * The carrier's USB-A socket: the H7's full-speed USB controller in host mode, through Arduino's
     * {@code Arduino_USBHostMbed5} library ({@code arduino-cli lib install Arduino_USBHostMbed5}). One device, no hubs;
     * {@link io.github.jabrena.juno.hardware.device.usb.Cp210xSerial} and the drivers built on it take it as their
     * {@link UsbHost}. The same instance every call; allocates nothing.
     */
    public UsbHost getUsbHost() {
        return NativeUsbHost.INSTANCE;
    }

    /** The GPIO context the carrier's header pins belong to; a HAT on the header drives its control lines through it. */
    public Gpio getGpio() {
        return gpio;
    }

    /**
     * The SPI bus on the header's pins 19, 21 and 23, which a HAT display and touch controller share: the board's
     * primary bus ({@link MCU#getSpi()}) unless the carrier was given another. Allocates nothing.
     */
    public Spi getSpi() {
        Spi bus = spi;
        return bus != null ? bus : MCU.getSpi();
    }

    /**
     * The I2C bus on the header's pins 3 (SDA) and 5 (SCL): the H7's I2C2, the core's {@code Wire2}, not the board's
     * primary bus ({@link MCU#getI2c()}). The same instance on every call; the first driver on it starts it.
     */
    public I2c getI2c() {
        return i2c;
    }

    /**
     * The serial port on the header's pins 8 (TX) and 10 (RX): the H7's {@code Serial3}. The same instance on every
     * call; call its {@link Uart#begin(int)} with the device's baud rate once before using it.
     */
    public Uart getUart() {
        return uart;
    }

    /** The chip select of a display on the header's SPI bus, pin 24 (D7). */
    public int getLcdChipSelect() {
        return lcdChipSelect;
    }

    /** The data/command line of a display on the header, pin 18 (PI7, raw index 161). */
    public int getLcdDataCommand() {
        return lcdDataCommand;
    }

    /** The reset line of a display on the header, pin 22 (D5). */
    public int getLcdReset() {
        return lcdReset;
    }

    /** The chip select of a touch controller on the header's SPI bus, pin 26 (D4). */
    public int getTouchChipSelect() {
        return touchChipSelect;
    }
}
