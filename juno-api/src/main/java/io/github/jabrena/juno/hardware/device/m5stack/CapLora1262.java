package io.github.jabrena.juno.hardware.device.m5stack;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.gps.NmeaGps;
import io.github.jabrena.juno.hardware.device.lora.Sx1262Radio;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.internal.NativeM5InternalI2c;
import io.github.jabrena.juno.hardware.internal.NativeUart;
import io.github.jabrena.juno.hardware.serial.Uart;
import io.github.jabrena.juno.hardware.spi.Spi;

/**
 * M5Stack's <a href="https://docs.m5stack.com/en/cap/Cap_LoRa-1262">Cap LoRa-1262</a> on a Cardputer-Adv's Cap-Bus:
 * an SX1262 LoRa radio (868 to 923 MHz, up to +22 dBm, TCXO on DIO3) and an ATGM336H GPS (GPS, BeiDou, GLONASS,
 * Galileo and QZSS, NMEA at 115200 baud). The radio shares the Cardputer's SPI bus with its microSD socket, behind its
 * own chip select; an IO expander on the internal I2C bus enables the antenna switch.
 *
 * <pre>
 *    Cardputer-Adv          Cap LoRa-1262
 *   +---------------+
 *   | G40  SCK      |------ SX1262 SCK      (shared with the microSD socket)
 *   | G14  MOSI     |------ SX1262 MOSI
 *   | G39  MISO     |------ SX1262 MISO
 *   | G5            |------ SX1262 NSS
 *   | G3            |------ SX1262 RESET
 *   | G6            |------ SX1262 BUSY
 *   | G4            |------ SX1262 DIO1     (unused: the driver polls)
 *   | G15  RX       |------ GPS TX          (Serial1)
 *   | G13  TX       |------ GPS RX
 *   | G8/G9  I2C    |------ PI4IOE5V6408 at 0x43, P0 = antenna switch enable
 *   +---------------+
 * </pre>
 *
 * <p>Create it once, at startup, then call {@link #begin()} and {@link Sx1262Radio#begin(int)}:
 *
 * <pre>{@code
 * CapLora1262 cap = new CapLora1262();
 * cap.begin();
 * Sx1262Radio radio = cap.getRadio();
 * radio.begin(868_000);
 * NmeaGps gps = cap.getGps();
 * }</pre>
 *
 * <p>The constructor allocates the radio's and the GPS's buffers; nothing allocates afterwards.
 *
 * @since 0.3.0
 */
public final class CapLora1262 {
    /** The SX1262's chip select. */
    public static final int LORA_NSS = 5;
    /** The SX1262's reset, active low. */
    public static final int LORA_RESET = 3;
    /** The SX1262's BUSY output. */
    public static final int LORA_BUSY = 6;
    /** The SX1262's DIO1 interrupt output. */
    public static final int LORA_IRQ = 4;
    /** The Cardputer's RX pin, wired to the GPS's TX. */
    public static final int GPS_RX = 15;
    /** The Cardputer's TX pin, wired to the GPS's RX. */
    public static final int GPS_TX = 13;
    /** The GPS's serial speed. */
    public static final int GPS_BAUD = 115_200;
    /** The hardware serial port the GPS is opened on: the core's {@code Serial1}. */
    public static final int GPS_UART_PORT = 1;
    /** The SX1262's TCXO supply on DIO3, as M5Stack's examples set it. */
    public static final int TCXO_MILLIVOLTS = 3_000;
    /** The PI4IOE5V6408 IO expander's I2C address. */
    public static final int EXPANDER_ADDRESS = 0x43;

    private static final int EXPANDER_ID = 0x01;
    private static final int EXPANDER_DIRECTION = 0x03;
    private static final int EXPANDER_OUTPUT = 0x05;
    private static final int EXPANDER_HIGH_IMPEDANCE = 0x07;
    private static final int ANTENNA_SWITCH = 0x01;

    private final Spi spi;
    private final I2c i2c;
    private final Sx1262Radio radio;
    private final NmeaGps gps;

    /** The Cap on the Cardputer's own SPI bus, pins, internal I2C bus and {@code Serial1}. */
    public CapLora1262() {
        this(MCU.getSpi(), MCU.getGpio(), NativeM5InternalI2c.i2c(), NativeUart.of(GPS_UART_PORT, GPS_RX, GPS_TX));
    }

    /** The Cap on buses and pins that a unit test can replace with mocks. */
    public CapLora1262(Spi spi, Gpio gpio, I2c i2c, Uart gpsUart) {
        this.spi = spi;
        this.i2c = i2c;
        this.radio = new Sx1262Radio(spi, gpio, LORA_NSS, LORA_RESET, LORA_BUSY, TCXO_MILLIVOLTS);
        this.gps = new NmeaGps(gpsUart);
    }

    /**
     * Starts the SPI bus, opens the GPS port at {@link #GPS_BAUD} and enables the antenna switch through the IO
     * expander. Returns whether the expander answered; without it the radio neither sends nor hears anything.
     */
    public boolean begin() {
        spi.begin();
        gps.begin(GPS_BAUD);
        if (i2c.readRegister(EXPANDER_ADDRESS, EXPANDER_ID) < 0) {
            return false;
        }
        setBits(EXPANDER_DIRECTION, ANTENNA_SWITCH, true);
        setBits(EXPANDER_HIGH_IMPEDANCE, ANTENNA_SWITCH, false);
        setBits(EXPANDER_OUTPUT, ANTENNA_SWITCH, true);
        return true;
    }

    /** The SX1262 LoRa radio; call {@link Sx1262Radio#begin(int)} after {@link #begin()}. */
    public Sx1262Radio getRadio() {
        return radio;
    }

    /** The GPS receiver, already opened by {@link #begin()}; call {@link NmeaGps#poll()} often. */
    public NmeaGps getGps() {
        return gps;
    }

    private void setBits(int register, int mask, boolean on) {
        int value = i2c.readRegister(EXPANDER_ADDRESS, register);
        if (value < 0) {
            return;
        }
        i2c.writeRegister(EXPANDER_ADDRESS, register, on ? value | mask : value & ~mask);
    }
}
