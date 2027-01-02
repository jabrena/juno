package io.github.jabrena.juno.hardware.device.grove.radio;

import io.github.jabrena.juno.hardware.serial.Uart;
import io.github.jabrena.juno.util.Delay;

/**
 * Seeed's <a href="https://wiki.seeedstudio.com/Grove_LoRa_Radio/">Grove LoRa Radio 433/868 MHz</a> on a Grove UART
 * socket. The module is an RFM95/RFM96 LoRa transceiver behind an ATmega168 that turns UART commands into the radio's
 * SPI register accesses at 57600 baud:
 *
 * <pre>
 *   write registers   host -&gt; 'W', register | 0x80, n, n data bytes        (no answer)
 *   read registers    host -&gt; 'R', register, n         module -&gt; n bytes
 *   interrupt         module -&gt; 'I' when DIO0, DIO1 or DIO2 rises
 * </pre>
 *
 * <p>An {@code 'I'} could land inside a read's answer, so {@link #begin(int)} maps every DIO line to "none" and the
 * driver polls the radio's IRQ flags instead. Packets use RadioHead's RF95 framing (a 4-byte to/from/id/flags header,
 * broadcast) with its default modem settings: 125 kHz bandwidth, coding rate 4/5, spreading factor 7, explicit header
 * and CRC, 8-symbol preamble, +13 dBm on PA_BOOST. {@link #setModem} and {@link #receiveRaw(byte[])} tune it to other
 * LoRa networks, such as Meshtastic, to listen to them. A module running Seeed's {@code rf95_client}/{@code rf95_server}
 * sketches at the same frequency talks to this driver.
 *
 * <pre>
 *    Hat socket UART         Grove cable        LoRa Radio module
 *   +-----------------+
 *   | RX   pin 10     |---- yellow --------------- TX
 *   | TX   pin 8      |---- white  --------------- RX
 *   | VCC  3V3        |---- red    --------------- VCC
 *   | GND             |---- black  --------------- GND
 *   +-----------------+
 * </pre>
 *
 * <p>Create it once, at startup; it allocates a 4-byte header buffer then and nothing afterwards. Respect the
 * band's duty cycle: 868 MHz in Europe allows 1%, so a 20-byte packet (about 60 ms on air) at most every 6 s.
 *
 * @since 0.3.0
 */
public final class GroveLoraRadio {
    /** The module's UART speed. */
    public static final int BAUD = 57600;
    /** The radio's {@link #version()}: an SX1276 die (RFM95/RFM96). */
    public static final int SX1276_VERSION = 0x12;
    /** The largest payload {@link #send(byte[], int)} takes: the 255-byte FIFO minus the 4-byte header. */
    public static final int MAX_PAYLOAD = 251;
    /** The largest packet {@link #sendRaw(byte[], int)} takes: the whole 255-byte FIFO. */
    public static final int MAX_RAW_PAYLOAD = 255;

    private static final int NO_ANSWER = -1;
    private static final int WRITE_MASK = 0x80;
    private static final int ANSWER_TIMEOUT_MICROS = 100_000;
    private static final int POLL_MICROS = 100;
    private static final int SEND_TIMEOUT_MILLIS = 2000;
    private static final int HEADER_LENGTH = 4;
    private static final int BROADCAST = 0xFF;
    private static final int ALL_FLAGS = 0xFF;

    private static final int REG_FIFO = 0x00;
    private static final int REG_OP_MODE = 0x01;
    private static final int REG_FRF_MSB = 0x06;
    private static final int REG_PA_CONFIG = 0x09;
    private static final int REG_FIFO_ADDR_PTR = 0x0D;
    private static final int REG_FIFO_TX_BASE = 0x0E;
    private static final int REG_FIFO_RX_BASE = 0x0F;
    private static final int REG_FIFO_RX_CURRENT = 0x10;
    private static final int REG_IRQ_FLAGS = 0x12;
    private static final int REG_RX_NB_BYTES = 0x13;
    private static final int REG_PACKET_SNR = 0x19;
    private static final int REG_PACKET_RSSI = 0x1A;
    private static final int REG_RSSI_VALUE = 0x1B;
    private static final int REG_MODEM_CONFIG1 = 0x1D;
    private static final int REG_MODEM_CONFIG2 = 0x1E;
    private static final int REG_PREAMBLE_MSB = 0x20;
    private static final int REG_PREAMBLE_LSB = 0x21;
    private static final int REG_PAYLOAD_LENGTH = 0x22;
    private static final int REG_MODEM_CONFIG3 = 0x26;
    private static final int REG_SYNC_WORD = 0x39;
    private static final int REG_DIO_MAPPING1 = 0x40;
    private static final int REG_DIO_MAPPING2 = 0x41;
    private static final int REG_VERSION = 0x42;
    private static final int REG_PA_DAC = 0x4D;

    private static final int MODE_SLEEP = 0x00;
    private static final int MODE_STANDBY = 0x01;
    private static final int MODE_TX = 0x03;
    private static final int MODE_RX_CONTINUOUS = 0x05;
    private static final int LONG_RANGE = 0x80;

    private static final int IRQ_RX_DONE = 0x40;
    private static final int IRQ_CRC_ERROR = 0x20;
    private static final int IRQ_TX_DONE = 0x08;

    private static final int[] BANDWIDTHS_HZ = {7_800, 10_400, 15_600, 20_800, 31_250, 41_700, 62_500, 125_000, 250_000,
        500_000};
    private static final int CRC_ON = 0x04;
    private static final int AGC_AUTO = 0x04;
    private static final int LOW_DATA_RATE_OPTIMIZE = 0x08;
    private static final int LONG_SYMBOL_MICROS = 16_000;
    /** RadioHead's defaults: 125 kHz, SF7, 4/5, 8 symbols, the SX1276's reset sync word. */
    private static final int DEFAULT_BANDWIDTH_HZ = 125_000;
    private static final int DEFAULT_SPREADING_FACTOR = 7;
    private static final int DEFAULT_CODING_RATE = 5;
    private static final int DEFAULT_PREAMBLE = 8;
    private static final int DEFAULT_SYNC_WORD = 0x12;
    private static final int PA_BOOST_13_DBM = 0x88;
    private static final int PA_DAC_DEFAULT = 0x04;
    private static final int DIO_NONE = 0xFF;
    private static final int HIGH_BAND_KHZ = 779_000;
    private static final int RSSI_OFFSET_HIGH_BAND = -157;
    private static final int RSSI_OFFSET_LOW_BAND = -164;

    private final Uart uart;
    private final byte[] header = new byte[HEADER_LENGTH];
    private int rssiOffset = RSSI_OFFSET_HIGH_BAND;
    private int lastRssi;
    private int lastSnr;
    private int nextId;

    /**
     * The module on {@code uart}, such as a Grove Base Hat's {@code getUart()}: opens it at {@link #BAUD}. Call
     * {@link #begin(int)} next.
     */
    public GroveLoraRadio(Uart uart) {
        this.uart = uart;
        uart.begin(BAUD);
    }

    /**
     * Puts the radio in LoRa mode on {@code frequencyKhz} (868000 for the 868 MHz module, 433000 for the 433 MHz one)
     * with the default modem settings, and leaves it in standby. Returns whether the radio answered as an SX1276.
     */
    public boolean begin(int frequencyKhz) {
        writeRegister(REG_OP_MODE, MODE_SLEEP | LONG_RANGE);
        Delay.millis(10);
        if (readRegister(REG_OP_MODE) != (MODE_SLEEP | LONG_RANGE) || version() != SX1276_VERSION) {
            return false;
        }
        writeRegister(REG_DIO_MAPPING1, DIO_NONE);
        writeRegister(REG_DIO_MAPPING2, DIO_NONE);
        writeRegister(REG_FIFO_TX_BASE, 0);
        writeRegister(REG_FIFO_RX_BASE, 0);
        writeRegister(REG_OP_MODE, MODE_STANDBY | LONG_RANGE);
        setModem(DEFAULT_BANDWIDTH_HZ, DEFAULT_SPREADING_FACTOR, DEFAULT_CODING_RATE, DEFAULT_PREAMBLE, DEFAULT_SYNC_WORD);
        setFrequency(frequencyKhz);
        writeRegister(REG_PA_DAC, PA_DAC_DEFAULT);
        writeRegister(REG_PA_CONFIG, PA_BOOST_13_DBM);
        return true;
    }

    /** The radio's silicon version register: {@link #SX1276_VERSION}, or -1 when the module does not answer. */
    public int version() {
        return readRegister(REG_VERSION);
    }

    /**
     * Sets the LoRa modulation, which every radio on a network must share: {@code bandwidthHz} (7800, 10400, 15600,
     * 20800, 31250, 41700, 62500, 125000, 250000 or 500000), {@code spreadingFactor} 7 to 12, coding rate 4/{@code
     * codingRate} with {@code codingRate} 5 to 8, {@code preambleSymbols} and {@code syncWord} (0x12 private, 0x34
     * LoRaWAN, 0x2B Meshtastic). Explicit header and CRC stay on; low-data-rate optimization is set when a symbol lasts
     * over 16 ms, as the SX1276 requires. Returns false, changing nothing, for a value outside those ranges.
     */
    public boolean setModem(int bandwidthHz, int spreadingFactor, int codingRate, int preambleSymbols, int syncWord) {
        int bandwidth = -1;
        for (int i = 0; i < BANDWIDTHS_HZ.length; i++) {
            if (BANDWIDTHS_HZ[i] == bandwidthHz) {
                bandwidth = i;
            }
        }
        if (bandwidth < 0 || spreadingFactor < 7 || spreadingFactor > 12 || codingRate < 5 || codingRate > 8
                || preambleSymbols < 6 || preambleSymbols > 0xFFFF || (syncWord & ~0xFF) != 0) {
            return false;
        }
        long symbolMicros = (1L << spreadingFactor) * 1_000_000L / bandwidthHz;
        writeRegister(REG_MODEM_CONFIG1, (bandwidth << 4) | ((codingRate - 4) << 1));
        writeRegister(REG_MODEM_CONFIG2, (spreadingFactor << 4) | CRC_ON);
        writeRegister(REG_MODEM_CONFIG3, AGC_AUTO | (symbolMicros > LONG_SYMBOL_MICROS ? LOW_DATA_RATE_OPTIMIZE : 0));
        writeRegister(REG_PREAMBLE_MSB, preambleSymbols >>> 8);
        writeRegister(REG_PREAMBLE_LSB, preambleSymbols & 0xFF);
        writeRegister(REG_SYNC_WORD, syncWord);
        return true;
    }

    /** Tunes the radio to {@code frequencyKhz}: the carrier register counts 32 MHz / 2^19 steps. */
    public void setFrequency(int frequencyKhz) {
        long frf = (long) frequencyKhz * 16_384L / 1000L;
        writeRegister(REG_FRF_MSB, (int) (frf >>> 16) & 0xFF);
        writeRegister(REG_FRF_MSB + 1, (int) (frf >>> 8) & 0xFF);
        writeRegister(REG_FRF_MSB + 2, (int) frf & 0xFF);
        rssiOffset = frequencyKhz >= HIGH_BAND_KHZ ? RSSI_OFFSET_HIGH_BAND : RSSI_OFFSET_LOW_BAND;
    }

    /**
     * Broadcasts the first {@code length} bytes of {@code data} (at most {@link #MAX_PAYLOAD}) and waits until they
     * are on air. Returns whether the radio reported the packet sent, and false without sending for a length outside
     * the payload range or {@code data}; the radio is left in standby either way, so call
     * {@link #startReceiving()} again to listen.
     */
    public boolean send(byte[] data, int length) {
        if (length < 0 || length > MAX_PAYLOAD || length > data.length) {
            return false;
        }
        header[0] = (byte) BROADCAST;
        header[1] = (byte) BROADCAST;
        header[2] = (byte) nextId;
        header[3] = 0;
        nextId = (nextId + 1) & 0xFF;
        return transmit(header, HEADER_LENGTH, data, length);
    }

    /**
     * Like {@link #send(byte[], int)}, but sends {@code data} as the whole packet, without RadioHead's header: for
     * radios that read raw LoRa payloads, such as an SX1262 on RadioLib or Juno's {@code Sx1262Radio}. Takes up to
     * {@link #MAX_RAW_PAYLOAD} bytes.
     */
    public boolean sendRaw(byte[] data, int length) {
        if (length < 0 || length > MAX_RAW_PAYLOAD || length > data.length) {
            return false;
        }
        return transmit(header, 0, data, length);
    }

    private boolean transmit(byte[] prefix, int prefixLength, byte[] data, int length) {
        writeRegister(REG_OP_MODE, MODE_STANDBY | LONG_RANGE);
        writeRegister(REG_FIFO_ADDR_PTR, 0);
        command('W', REG_FIFO | WRITE_MASK, prefixLength + length);
        if (prefixLength > 0) {
            uart.write(prefix, prefixLength);
        }
        uart.write(data, length);
        writeRegister(REG_PAYLOAD_LENGTH, prefixLength + length);
        writeRegister(REG_IRQ_FLAGS, ALL_FLAGS);
        writeRegister(REG_OP_MODE, MODE_TX | LONG_RANGE);
        boolean sent = false;
        for (int waited = 0; waited < SEND_TIMEOUT_MILLIS && !sent; waited++) {
            Delay.millis(1);
            int flags = readRegister(REG_IRQ_FLAGS);
            sent = flags != NO_ANSWER && (flags & IRQ_TX_DONE) != 0;
        }
        writeRegister(REG_IRQ_FLAGS, ALL_FLAGS);
        writeRegister(REG_OP_MODE, MODE_STANDBY | LONG_RANGE);
        return sent;
    }

    /** Listens continuously; poll {@link #receive(byte[])} for packets. */
    public void startReceiving() {
        writeRegister(REG_IRQ_FLAGS, ALL_FLAGS);
        writeRegister(REG_OP_MODE, MODE_RX_CONTINUOUS | LONG_RANGE);
    }

    /**
     * Copies the payload of a packet received since the last call into {@code buffer}, without RadioHead's header,
     * and returns its length; bytes beyond {@code buffer} are dropped. Returns -1 when no packet is waiting, or when
     * one arrived damaged (bad CRC or shorter than the header). The radio keeps listening.
     */
    public int receive(byte[] buffer) {
        return readPacket(buffer, HEADER_LENGTH);
    }

    /**
     * Like {@link #receive(byte[])}, but copies the whole packet, header included: for networks that do not use
     * RadioHead's framing, such as Meshtastic or LoRaWAN.
     */
    public int receiveRaw(byte[] buffer) {
        return readPacket(buffer, 0);
    }

    private int readPacket(byte[] buffer, int skip) {
        int flags = readRegister(REG_IRQ_FLAGS);
        if (flags == NO_ANSWER || (flags & IRQ_RX_DONE) == 0) {
            return NO_ANSWER;
        }
        writeRegister(REG_IRQ_FLAGS, ALL_FLAGS);
        int total = readRegister(REG_RX_NB_BYTES);
        if ((flags & IRQ_CRC_ERROR) != 0 || total < skip) {
            return NO_ANSWER;
        }
        writeRegister(REG_FIFO_ADDR_PTR, readRegister(REG_FIFO_RX_CURRENT));
        command('R', REG_FIFO, total);
        int copied = 0;
        for (int i = 0; i < total; i++) {
            int value = nextByte();
            if (value == NO_ANSWER) {
                return NO_ANSWER;
            }
            if (i >= skip && copied < buffer.length) {
                buffer[copied++] = (byte) value;
            }
        }
        lastSnr = (byte) readRegister(REG_PACKET_SNR) / 4;
        lastRssi = readRegister(REG_PACKET_RSSI) + rssiOffset;
        return copied;
    }

    /**
     * The signal strength on the channel right now, in dBm, while receiving: the noise floor when the band is quiet,
     * higher while any transmitter is on air, even one the radio cannot decode. {@link Integer#MIN_VALUE} when the
     * module does not answer.
     */
    public int currentRssi() {
        int value = readRegister(REG_RSSI_VALUE);
        return value == NO_ANSWER ? Integer.MIN_VALUE : value + rssiOffset;
    }

    /** The signal strength of the last received packet, in dBm. */
    public int lastRssi() {
        return lastRssi;
    }

    /** The signal-to-noise ratio of the last received packet, in dB. */
    public int lastSnr() {
        return lastSnr;
    }

    private void writeRegister(int register, int value) {
        command('W', register | WRITE_MASK, 1);
        uart.write(value);
    }

    private int readRegister(int register) {
        command('R', register, 1);
        return nextByte();
    }

    /** Starts a command after dropping stale bytes, such as an {@code 'I'} the module sent before its DIOs were muted. */
    private void command(int code, int register, int length) {
        while (uart.available() > 0) {
            uart.read();
        }
        uart.write(code);
        uart.write(register);
        uart.write(length);
    }

    private int nextByte() {
        for (int waited = 0; waited < ANSWER_TIMEOUT_MICROS; waited += POLL_MICROS) {
            if (uart.available() > 0) {
                return uart.read();
            }
            Delay.micros(POLL_MICROS);
        }
        return NO_ANSWER;
    }
}
