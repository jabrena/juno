package io.github.jabrena.juno.hardware.device.lora;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.spi.Spi;
import io.github.jabrena.juno.util.Delay;

/**
 * A Semtech <a href="https://www.semtech.com/products/wireless-rf/lora-connect/sx1262">SX1262</a> LoRa transceiver
 * on the SPI bus, such as the one on M5Stack's Cap LoRa-1262. The radio takes opcode commands while its chip select
 * is low and raises BUSY while it works on one, so every command first waits for BUSY to fall:
 *
 * <pre>
 *   command     host -&gt; opcode, parameters...
 *   status      host -&gt; opcode, NOP, NOP...      radio -&gt; status, values...
 *   register    host -&gt; 0x0D/0x1D, address (16 bit), data or NOP
 *   buffer      host -&gt; 0x0E/0x1E, offset, data or NOP
 * </pre>
 *
 * <p>The driver polls the radio's IRQ status over SPI, so it needs no interrupt pin. Packets are raw LoRa payloads
 * with an explicit header and CRC, as RadioLib's {@code SX1262} sends them, so this driver talks to a board running
 * RadioLib with the same frequency, {@link #setModem modem settings} and sync word. The defaults are 125 kHz,
 * spreading factor 9, coding rate 4/7, a 8-symbol preamble and the private sync word 0x12, at +14 dBm.
 *
 * <p>Create it once, at startup; it allocates one 8-byte command buffer then and nothing afterwards. Respect the
 * band's duty cycle: 868 MHz in Europe allows 1%, so a 30-byte packet at the defaults (about 200 ms on air) at most
 * every 20 s.
 *
 * @since 0.3.0
 */
@SuppressWarnings("PMD.GodClass")
public final class Sx1262Radio {
    /** The largest payload {@link #send(byte[], int)} takes: the whole 256-byte buffer, minus one length byte. */
    public static final int MAX_PAYLOAD = 255;
    /** No TCXO: the radio runs from a crystal on XTA/XTB. */
    public static final int NO_TCXO = 0;

    private static final int NO_PACKET = -1;
    /** Well under the SX1262's 16 MHz; set on every select, since the bus can be shared, as with an SD card. */
    private static final int SPI_CLOCK_HZ = 8_000_000;
    private static final int BUSY_POLL_MICROS = 20;
    private static final int BUSY_TIMEOUT_POLLS = 5_000;
    private static final int SEND_TIMEOUT_MILLIS = 15_000;

    private static final int CMD_SET_STANDBY = 0x80;
    private static final int CMD_SET_REGULATOR_MODE = 0x96;
    private static final int CMD_SET_DIO3_AS_TCXO = 0x97;
    private static final int CMD_CALIBRATE = 0x89;
    private static final int CMD_CALIBRATE_IMAGE = 0x98;
    private static final int CMD_CLEAR_DEVICE_ERRORS = 0x07;
    private static final int CMD_SET_DIO2_AS_RF_SWITCH = 0x9D;
    private static final int CMD_SET_PACKET_TYPE = 0x8A;
    private static final int CMD_SET_BUFFER_BASE = 0x8F;
    private static final int CMD_SET_RF_FREQUENCY = 0x86;
    private static final int CMD_SET_PA_CONFIG = 0x95;
    private static final int CMD_SET_TX_PARAMS = 0x8E;
    private static final int CMD_SET_MODULATION = 0x8B;
    private static final int CMD_SET_PACKET_PARAMS = 0x8C;
    private static final int CMD_SET_DIO_IRQ = 0x08;
    private static final int CMD_GET_IRQ_STATUS = 0x12;
    private static final int CMD_CLEAR_IRQ_STATUS = 0x02;
    private static final int CMD_WRITE_REGISTER = 0x0D;
    private static final int CMD_READ_REGISTER = 0x1D;
    private static final int CMD_WRITE_BUFFER = 0x0E;
    private static final int CMD_READ_BUFFER = 0x1E;
    private static final int CMD_SET_TX = 0x83;
    private static final int CMD_SET_RX = 0x82;
    private static final int CMD_GET_RX_BUFFER_STATUS = 0x13;
    private static final int CMD_GET_PACKET_STATUS = 0x14;
    private static final int CMD_GET_RSSI_INST = 0x15;

    private static final int REG_SYNC_WORD = 0x0740;
    private static final int REG_IQ_POLARITY = 0x0736;
    private static final int REG_TX_MODULATION = 0x0889;
    private static final int REG_RX_GAIN = 0x08AC;
    private static final int REG_TX_CLAMP = 0x08D8;
    private static final int REG_OCP = 0x08E7;

    private static final int RESET_SYNC_WORD_MSB = 0x14;
    private static final int RESET_SYNC_WORD_LSB = 0x24;
    private static final int STANDBY_RC = 0x00;
    private static final int REGULATOR_LDO = 0x00;
    private static final int PACKET_TYPE_LORA = 0x01;
    private static final int CALIBRATE_ALL = 0x7F;
    /** 5 ms for the TCXO to settle, in the radio's 15.625 us steps. */
    private static final int TCXO_DELAY_STEPS = 320;
    private static final int RX_GAIN_BOOSTED = 0x96;
    /** 140 mA, in the radio's 2.5 mA steps: the SX1262's full-power limit. */
    private static final int OCP_140_MA = 0x38;
    private static final int TX_CLAMP_MASK = 0x1E;
    private static final int RAMP_200_US = 0x04;
    private static final int TIMEOUT_NONE = 0x00;
    private static final int RX_CONTINUOUS = 0xFF;

    private static final int IRQ_TX_DONE = 0x0001;
    private static final int IRQ_RX_DONE = 0x0002;
    private static final int IRQ_HEADER_ERROR = 0x0020;
    private static final int IRQ_CRC_ERROR = 0x0040;
    private static final int IRQ_TIMEOUT = 0x0200;
    private static final int IRQ_USED = IRQ_TX_DONE | IRQ_RX_DONE | IRQ_HEADER_ERROR | IRQ_CRC_ERROR | IRQ_TIMEOUT;

    private static final int[] BANDWIDTHS_HZ = {7_800, 10_400, 15_600, 20_800, 31_250, 41_700, 62_500, 125_000,
        250_000, 500_000};
    private static final int[] BANDWIDTH_CODES = {0x00, 0x08, 0x01, 0x09, 0x02, 0x0A, 0x03, 0x04, 0x05, 0x06};
    private static final int[] TCXO_MILLIVOLTS = {1_600, 1_700, 1_800, 2_200, 2_400, 2_700, 3_000, 3_300};
    private static final int WIDEST_BANDWIDTH_HZ = 500_000;
    private static final int LONG_SYMBOL_MICROS = 16_000;

    private static final int DEFAULT_BANDWIDTH_HZ = 125_000;
    private static final int DEFAULT_SPREADING_FACTOR = 9;
    private static final int DEFAULT_CODING_RATE = 7;
    private static final int DEFAULT_PREAMBLE = 8;
    private static final int DEFAULT_SYNC_WORD = 0x12;
    private static final int DEFAULT_POWER_DBM = 14;
    private static final int MIN_POWER_DBM = -9;
    private static final int MAX_POWER_DBM = 22;

    private final Spi spi;
    private final Gpio gpio;
    private final int chipSelect;
    private final int reset;
    private final int busy;
    private final int tcxoMillivolts;
    private final byte[] frame = new byte[8];
    private int preambleSymbols = DEFAULT_PREAMBLE;
    private int lastRssi;
    private int lastSnr;

    /**
     * The radio on {@code spi}, which the caller has begun, with its chip select, reset and BUSY on {@code gpio}'s pins {@code chipSelect},
     * {@code reset} and {@code busy}, its TCXO powered from DIO3 at {@code tcxoMillivolts} (1600, 1700, 1800, 2200,
     * 2400, 2700, 3000 or 3300), or {@link #NO_TCXO}. Call {@link #begin(int)} next.
     */
    public Sx1262Radio(Spi spi, Gpio gpio, int chipSelect, int reset, int busy, int tcxoMillivolts) {
        this.spi = spi;
        this.gpio = gpio;
        this.chipSelect = chipSelect;
        this.reset = reset;
        this.busy = busy;
        this.tcxoMillivolts = tcxoMillivolts;
    }

    /**
     * Resets the radio and puts it in LoRa mode on {@code frequencyKhz} (868000 in Europe, 915000 in the Americas)
     * with the default modem settings, DIO2 driving the antenna switch, and leaves it in standby. Returns whether the
     * radio answered as an SX126x; false also when it stayed BUSY.
     */
    public boolean begin(int frequencyKhz) {
        gpio.pinMode(chipSelect, gpio.getOutput());
        gpio.digitalWrite(chipSelect, true);
        gpio.pinMode(busy, gpio.getInput());
        gpio.pinMode(reset, gpio.getOutput());
        gpio.digitalWrite(reset, false);
        Delay.millis(2);
        gpio.digitalWrite(reset, true);
        Delay.millis(10);
        if (!waitWhileBusy()) {
            return false;
        }
        command2(CMD_SET_STANDBY, STANDBY_RC);
        if (readRegister(REG_SYNC_WORD) != RESET_SYNC_WORD_MSB
                || readRegister(REG_SYNC_WORD + 1) != RESET_SYNC_WORD_LSB) {
            return false;
        }
        command2(CMD_SET_REGULATOR_MODE, REGULATOR_LDO);
        int tcxo = tcxoCode();
        if (tcxo >= 0) {
            frame[0] = (byte) CMD_SET_DIO3_AS_TCXO;
            frame[1] = (byte) tcxo;
            frame[2] = (byte) (TCXO_DELAY_STEPS >>> 16);
            frame[3] = (byte) (TCXO_DELAY_STEPS >>> 8);
            frame[4] = (byte) TCXO_DELAY_STEPS;
            exchange(5);
            command2(CMD_CALIBRATE, CALIBRATE_ALL);
            Delay.millis(5);
            waitWhileBusy();
            command3(CMD_CLEAR_DEVICE_ERRORS, 0, 0);
        }
        command2(CMD_SET_DIO2_AS_RF_SWITCH, 1);
        command2(CMD_SET_PACKET_TYPE, PACKET_TYPE_LORA);
        command3(CMD_SET_BUFFER_BASE, 0, 0);
        setModem(DEFAULT_BANDWIDTH_HZ, DEFAULT_SPREADING_FACTOR, DEFAULT_CODING_RATE, DEFAULT_PREAMBLE,
                DEFAULT_SYNC_WORD);
        setFrequency(frequencyKhz);
        frame[0] = (byte) CMD_SET_PA_CONFIG;
        frame[1] = 0x04;
        frame[2] = 0x07;
        frame[3] = 0x00;
        frame[4] = 0x01;
        exchange(5);
        writeRegister(REG_OCP, OCP_140_MA);
        writeRegister(REG_TX_CLAMP, readRegister(REG_TX_CLAMP) | TX_CLAMP_MASK);
        writeRegister(REG_RX_GAIN, RX_GAIN_BOOSTED);
        setTxPower(DEFAULT_POWER_DBM);
        frame[0] = (byte) CMD_SET_DIO_IRQ;
        frame[1] = (byte) (IRQ_USED >>> 8);
        frame[2] = (byte) IRQ_USED;
        frame[3] = (byte) (IRQ_USED >>> 8);
        frame[4] = (byte) IRQ_USED;
        frame[5] = 0;
        frame[6] = 0;
        frame[7] = 0;
        exchange(8);
        clearIrq();
        return true;
    }

    /**
     * Sets the LoRa modulation, which every radio on a network must share: {@code bandwidthHz} (7800, 10400, 15600,
     * 20800, 31250, 41700, 62500, 125000, 250000 or 500000), {@code spreadingFactor} 5 to 12, coding rate
     * 4/{@code codingRate} with {@code codingRate} 5 to 8, {@code preambleSymbols} and the one-byte {@code syncWord}
     * (0x12 private, 0x34 LoRaWAN, 0x2B Meshtastic), spread over the SX126x's two sync-word registers as RadioLib does.
     * Low-data-rate optimization is set when a symbol lasts over 16 ms. Returns false, changing nothing, for a value
     * outside those ranges.
     */
    public boolean setModem(int bandwidthHz, int spreadingFactor, int codingRate, int preambleSymbols, int syncWord) {
        int bandwidth = -1;
        for (int i = 0; i < BANDWIDTHS_HZ.length; i++) {
            if (BANDWIDTHS_HZ[i] == bandwidthHz) {
                bandwidth = i;
            }
        }
        if (bandwidth < 0 || spreadingFactor < 5 || spreadingFactor > 12 || codingRate < 5 || codingRate > 8
                || preambleSymbols < 1 || preambleSymbols > 0xFFFF || (syncWord & ~0xFF) != 0) {
            return false;
        }
        long symbolMicros = (1L << spreadingFactor) * 1_000_000L / bandwidthHz;
        frame[0] = (byte) CMD_SET_MODULATION;
        frame[1] = (byte) spreadingFactor;
        frame[2] = (byte) BANDWIDTH_CODES[bandwidth];
        frame[3] = (byte) (codingRate - 4);
        frame[4] = (byte) (symbolMicros > LONG_SYMBOL_MICROS ? 1 : 0);
        exchange(5);
        int modulation = readRegister(REG_TX_MODULATION);
        writeRegister(REG_TX_MODULATION, bandwidthHz == WIDEST_BANDWIDTH_HZ ? modulation & ~0x04 : modulation | 0x04);
        this.preambleSymbols = preambleSymbols;
        setPacketParams(MAX_PAYLOAD);
        writeRegister(REG_SYNC_WORD, (syncWord & 0xF0) | 0x04);
        writeRegister(REG_SYNC_WORD + 1, ((syncWord & 0x0F) << 4) | 0x04);
        return true;
    }

    /**
     * Tunes the radio to {@code frequencyKhz}, first calibrating its image rejection for the band around it. The
     * carrier register counts 32 MHz / 2^25 steps.
     */
    public void setFrequency(int frequencyKhz) {
        frame[0] = (byte) CMD_CALIBRATE_IMAGE;
        if (frequencyKhz >= 902_000) {
            frame[1] = (byte) 0xE1;
            frame[2] = (byte) 0xE9;
        } else if (frequencyKhz >= 863_000) {
            frame[1] = (byte) 0xD7;
            frame[2] = (byte) 0xDB;
        } else if (frequencyKhz >= 779_000) {
            frame[1] = (byte) 0xC1;
            frame[2] = (byte) 0xC5;
        } else if (frequencyKhz >= 470_000) {
            frame[1] = (byte) 0x75;
            frame[2] = (byte) 0x81;
        } else {
            frame[1] = (byte) 0x6B;
            frame[2] = (byte) 0x6F;
        }
        exchange(3);
        long frf = (long) frequencyKhz * 33_554_432L / 32_000L;
        frame[0] = (byte) CMD_SET_RF_FREQUENCY;
        frame[1] = (byte) (frf >>> 24);
        frame[2] = (byte) (frf >>> 16);
        frame[3] = (byte) (frf >>> 8);
        frame[4] = (byte) frf;
        exchange(5);
    }

    /**
     * Sets the transmit power, {@code dbm} from -9 to +22 on the SX1262's high-power amplifier. Returns false,
     * changing nothing, outside that range. Check the band's limit: 868 MHz in Europe allows +14 dBm on most channels.
     */
    public boolean setTxPower(int dbm) {
        if (dbm < MIN_POWER_DBM || dbm > MAX_POWER_DBM) {
            return false;
        }
        command3(CMD_SET_TX_PARAMS, dbm, RAMP_200_US);
        return true;
    }

    /**
     * Sends the first {@code length} bytes of {@code data} (at most {@link #MAX_PAYLOAD}) and waits until they are on
     * air. Returns whether the radio reported the packet sent, and false without sending for a length outside the
     * payload range or {@code data}; the radio is left in standby either way, so call {@link #startReceiving()} again
     * to listen.
     */
    public boolean send(byte[] data, int length) {
        if (length < 0 || length > MAX_PAYLOAD || length > data.length) {
            return false;
        }
        command2(CMD_SET_STANDBY, STANDBY_RC);
        setPacketParams(length);
        if (!select()) {
            return false;
        }
        spi.transfer(CMD_WRITE_BUFFER);
        spi.transfer(0);
        for (int i = 0; i < length; i++) {
            spi.transfer(data[i]);
        }
        deselect();
        clearIrq();
        frame[0] = (byte) CMD_SET_TX;
        frame[1] = TIMEOUT_NONE;
        frame[2] = TIMEOUT_NONE;
        frame[3] = TIMEOUT_NONE;
        exchange(4);
        boolean sent = false;
        for (int waited = 0; waited < SEND_TIMEOUT_MILLIS && !sent; waited++) {
            Delay.millis(1);
            sent = (irqStatus() & IRQ_TX_DONE) != 0;
        }
        clearIrq();
        command2(CMD_SET_STANDBY, STANDBY_RC);
        return sent;
    }

    /** Listens continuously; poll {@link #receive(byte[])} for packets. */
    public void startReceiving() {
        command2(CMD_SET_STANDBY, STANDBY_RC);
        setPacketParams(MAX_PAYLOAD);
        clearIrq();
        frame[0] = (byte) CMD_SET_RX;
        frame[1] = (byte) RX_CONTINUOUS;
        frame[2] = (byte) RX_CONTINUOUS;
        frame[3] = (byte) RX_CONTINUOUS;
        exchange(4);
    }

    /**
     * Copies the payload of a packet received since the last call into {@code buffer} and returns its length; bytes
     * beyond {@code buffer} are dropped. Returns -1 when no packet is waiting, or when one arrived damaged (bad header
     * or CRC). The radio keeps listening.
     */
    public int receive(byte[] buffer) {
        int irq = irqStatus();
        if ((irq & IRQ_RX_DONE) == 0) {
            return NO_PACKET;
        }
        clearIrq();
        if ((irq & (IRQ_CRC_ERROR | IRQ_HEADER_ERROR)) != 0) {
            return NO_PACKET;
        }
        fillNops(CMD_GET_RX_BUFFER_STATUS, 4);
        exchange(4);
        int total = frame[2] & 0xFF;
        int start = frame[3] & 0xFF;
        if (!select()) {
            return NO_PACKET;
        }
        spi.transfer(CMD_READ_BUFFER);
        spi.transfer(start);
        spi.transfer(0);
        int copied = 0;
        for (int i = 0; i < total; i++) {
            int value = spi.transfer(0);
            if (copied < buffer.length) {
                buffer[copied++] = (byte) value;
            }
        }
        deselect();
        fillNops(CMD_GET_PACKET_STATUS, 5);
        exchange(5);
        lastRssi = -(frame[2] & 0xFF) / 2;
        lastSnr = frame[3] / 4;
        return copied;
    }

    /**
     * The signal strength on the channel right now, in dBm, while receiving: the noise floor when the band is quiet,
     * higher while any transmitter is on air, even one the radio cannot decode.
     */
    public int currentRssi() {
        fillNops(CMD_GET_RSSI_INST, 3);
        exchange(3);
        return -(frame[2] & 0xFF) / 2;
    }

    /** The signal strength of the last received packet, in dBm. */
    public int lastRssi() {
        return lastRssi;
    }

    /** The signal-to-noise ratio of the last received packet, in dB. */
    public int lastSnr() {
        return lastSnr;
    }

    private int tcxoCode() {
        for (int i = 0; i < TCXO_MILLIVOLTS.length; i++) {
            if (TCXO_MILLIVOLTS[i] == tcxoMillivolts) {
                return i;
            }
        }
        return -1;
    }

    private void setPacketParams(int payloadLength) {
        frame[0] = (byte) CMD_SET_PACKET_PARAMS;
        frame[1] = (byte) (preambleSymbols >>> 8);
        frame[2] = (byte) preambleSymbols;
        frame[3] = 0x00;
        frame[4] = (byte) payloadLength;
        frame[5] = 0x01;
        frame[6] = 0x00;
        exchange(7);
        writeRegister(REG_IQ_POLARITY, readRegister(REG_IQ_POLARITY) | 0x04);
    }

    private int irqStatus() {
        fillNops(CMD_GET_IRQ_STATUS, 4);
        exchange(4);
        return ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
    }

    private void clearIrq() {
        command3(CMD_CLEAR_IRQ_STATUS, 0xFF, 0xFF);
    }

    private void writeRegister(int address, int value) {
        frame[0] = (byte) CMD_WRITE_REGISTER;
        frame[1] = (byte) (address >>> 8);
        frame[2] = (byte) address;
        frame[3] = (byte) value;
        exchange(4);
    }

    private int readRegister(int address) {
        frame[0] = (byte) CMD_READ_REGISTER;
        frame[1] = (byte) (address >>> 8);
        frame[2] = (byte) address;
        frame[3] = 0;
        frame[4] = 0;
        exchange(5);
        return frame[4] & 0xFF;
    }

    private void command2(int opcode, int parameter) {
        frame[0] = (byte) opcode;
        frame[1] = (byte) parameter;
        exchange(2);
    }

    private void command3(int opcode, int first, int second) {
        frame[0] = (byte) opcode;
        frame[1] = (byte) first;
        frame[2] = (byte) second;
        exchange(3);
    }

    private void fillNops(int opcode, int length) {
        frame[0] = (byte) opcode;
        for (int i = 1; i < length; i++) {
            frame[i] = 0;
        }
    }

    /** Clocks the first {@code length} bytes of the command buffer out, leaving the radio's answer in their place. */
    private void exchange(int length) {
        if (select()) {
            spi.transfer(frame, length);
            deselect();
        }
    }

    private boolean select() {
        if (!waitWhileBusy()) {
            return false;
        }
        spi.setClock(SPI_CLOCK_HZ);
        gpio.digitalWrite(chipSelect, false);
        return true;
    }

    private void deselect() {
        gpio.digitalWrite(chipSelect, true);
    }

    private boolean waitWhileBusy() {
        for (int polls = 0; polls < BUSY_TIMEOUT_POLLS; polls++) {
            if (!gpio.digitalRead(busy)) {
                return true;
            }
            Delay.micros(BUSY_POLL_MICROS);
        }
        return false;
    }
}
