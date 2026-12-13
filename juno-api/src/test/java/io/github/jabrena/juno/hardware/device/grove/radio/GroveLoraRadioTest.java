package io.github.jabrena.juno.hardware.device.grove.radio;

import io.github.jabrena.juno.hardware.serial.Uart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Grove LoRa Radio over its UART-to-SPI bridge")
class GroveLoraRadioTest {

    @Test
    @DisplayName("Configures LoRa mode, 868 MHz, the RadioHead modem defaults and muted DIOs")
    void shouldConfigureTheRadio() {
        // Given
        FakeBridge bridge = new FakeBridge();

        // When
        boolean started = new GroveLoraRadio(bridge).begin(868_000);

        // Then
        assertThat(started).isTrue();
        assertThat(bridge.baud).isEqualTo(57_600);
        assertThat(bridge.registers(0x06, 3)).containsExactly(0xD9, 0x00, 0x00);
        assertThat(bridge.registers(0x1D, 2)).containsExactly(0x72, 0x74);
        assertThat(bridge.registers(0x40, 2)).containsExactly(0xFF, 0xFF);
        assertThat(bridge.registers(0x09, 1)).containsExactly(0x88);
        assertThat(bridge.registers(0x01, 1)).containsExactly(0x81);
    }

    @Test
    @DisplayName("Reports a module that does not answer")
    void shouldFailWithoutAModule() {
        // Given
        FakeBridge bridge = new FakeBridge();
        bridge.silent = true;

        // When
        GroveLoraRadio radio = new GroveLoraRadio(bridge);

        // Then
        assertThat(radio.begin(868_000)).isFalse();
        assertThat(radio.version()).isEqualTo(-1);
    }

    @Test
    @DisplayName("Ignores a stale interrupt byte before a command")
    void shouldDropStaleInterruptBytes() {
        // Given
        FakeBridge bridge = new FakeBridge();
        bridge.answer.add((int) 'I');

        // When & Then
        assertThat(new GroveLoraRadio(bridge).version()).isEqualTo(0x12);
    }

    @Test
    @DisplayName("Sends a broadcast RadioHead frame and waits for TxDone")
    void shouldSendAFrame() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(868_000);
        byte[] payload = "Juno".getBytes(StandardCharsets.US_ASCII);

        // When
        boolean sent = radio.send(payload, payload.length);

        // Then
        assertThat(sent).isTrue();
        assertThat(bridge.transmitted).containsExactly(0xFF, 0xFF, 0x00, 0x00, 'J', 'u', 'n', 'o');
        assertThat(bridge.registers(0x01, 1)).containsExactly(0x81);
    }

    @Test
    @DisplayName("Rejects a payload larger than the FIFO")
    void shouldRejectOversizedPayloads() {
        // Given
        GroveLoraRadio radio = new GroveLoraRadio(new FakeBridge());

        // When & Then
        assertThat(radio.send(new byte[252], 252)).isFalse();
        assertThat(radio.send(new byte[2], 3)).isFalse();
    }

    @Test
    @DisplayName("Returns a received payload without the header, with its RSSI and SNR")
    void shouldReceiveAPacket() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(868_000);
        radio.startReceiving();
        assertThat(radio.receive(new byte[8])).isEqualTo(-1);
        bridge.deliver(new int[] {0xFF, 0xFF, 7, 0, 'H', 'i', '!'}, 0x40, 100, 20);
        byte[] buffer = new byte[2];

        // When
        int length = radio.receive(buffer);

        // Then
        assertThat(length).isEqualTo(2);
        assertThat(new String(buffer, StandardCharsets.US_ASCII)).isEqualTo("Hi");
        assertThat(radio.lastRssi()).isEqualTo(-57);
        assertThat(radio.lastSnr()).isEqualTo(5);
    }

    @Test
    @DisplayName("Drops a packet with a CRC error")
    void shouldDropDamagedPackets() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(433_000);
        bridge.deliver(new int[] {0xFF, 0xFF, 0, 0, 'x'}, 0x40 | 0x20, 100, 0);

        // When & Then
        assertThat(radio.receive(new byte[8])).isEqualTo(-1);
    }

    @Test
    @DisplayName("Tunes the modem to Meshtastic's EU_868 LongFast preset")
    void shouldConfigureMeshtasticLongFast() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(869_525);

        // When
        boolean set = radio.setModem(250_000, 11, 5, 16, 0x2B);

        // Then
        assertThat(set).isTrue();
        assertThat(bridge.registers(0x06, 3)).containsExactly(0xD9, 0x61, 0x99);
        assertThat(bridge.registers(0x1D, 2)).containsExactly(0x82, 0xB4);
        assertThat(bridge.registers(0x26, 1)).containsExactly(0x04);
        assertThat(bridge.registers(0x20, 2)).containsExactly(0x00, 0x10);
        assertThat(bridge.registers(0x39, 1)).containsExactly(0x2B);
    }

    @Test
    @DisplayName("Turns on low-data-rate optimization for symbols over 16 ms and rejects unknown settings")
    void shouldOptimizeLongSymbolsAndRejectBadSettings() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);

        // When
        boolean set = radio.setModem(125_000, 12, 8, 8, 0x34);

        // Then
        assertThat(set).isTrue();
        assertThat(bridge.registers(0x1D, 2)).containsExactly(0x78, 0xC4);
        assertThat(bridge.registers(0x26, 1)).containsExactly(0x0C);
        assertThat(radio.setModem(100_000, 7, 5, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 13, 5, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 9, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 5, 8, 0x100)).isFalse();
        assertThat(bridge.registers(0x39, 1)).containsExactly(0x34);
    }

    @Test
    @DisplayName("Returns a whole raw packet, header included")
    void shouldReceiveARawPacket() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(869_525);
        bridge.deliver(new int[] {1, 2, 3}, 0x40, 80, 0);
        byte[] buffer = new byte[8];

        // When
        int length = radio.receiveRaw(buffer);

        // Then
        assertThat(length).isEqualTo(3);
        assertThat(Arrays.copyOf(buffer, 3)).containsExactly(1, 2, 3);
    }

    @Test
    @DisplayName("Reads the channel's current signal strength in dBm")
    void shouldReadTheCurrentRssi() {
        // Given
        FakeBridge bridge = new FakeBridge();
        GroveLoraRadio radio = new GroveLoraRadio(bridge);
        radio.begin(868_000);
        bridge.registers[0x1B] = 40;

        // When & Then
        assertThat(radio.currentRssi()).isEqualTo(-117);
        bridge.silent = true;
        assertThat(radio.currentRssi()).isEqualTo(Integer.MIN_VALUE);
    }

    /** The module's ATmega168 firmware over an SX1276 register map: 'W' reg|0x80 n data..., 'R' reg n. */
    private static final class FakeBridge implements Uart {
        final int[] registers = new int[0x80];
        final int[] fifo = new int[256];
        final Deque<Integer> answer = new ArrayDeque<>();
        final Deque<Integer> command = new ArrayDeque<>();
        int[] transmitted = new int[0];
        int baud;
        boolean silent;

        FakeBridge() {
            registers[0x42] = 0x12;
        }

        int[] registers(int first, int count) {
            return Arrays.copyOfRange(registers, first, first + count);
        }

        void deliver(int[] frame, int flags, int rssi, int snr) {
            for (int i = 0; i < frame.length; i++) {
                fifo[0x20 + i] = frame[i];
            }
            registers[0x10] = 0x20;
            registers[0x13] = frame.length;
            registers[0x12] = flags;
            registers[0x1A] = rssi;
            registers[0x19] = snr;
        }

        @Override
        public void begin(int baud) {
            this.baud = baud;
        }

        @Override
        public int available() {
            return answer.size();
        }

        @Override
        public int read() {
            Integer value = answer.poll();
            return value == null ? -1 : value;
        }

        @Override
        public void write(int value) {
            command.add(value & 0xFF);
            execute();
        }

        @Override
        public int write(byte[] data, int length) {
            for (int i = 0; i < length; i++) {
                write(data[i]);
            }
            return length;
        }

        private void execute() {
            if (command.size() < 3) {
                return;
            }
            Integer[] bytes = command.toArray(new Integer[0]);
            int register = bytes[1] & 0x7F;
            int length = bytes[2];
            if (bytes[0] == 'R') {
                command.clear();
                if (!silent) {
                    for (int i = 0; i < length; i++) {
                        answer.add(register == 0x00 ? fifo[registers[0x0D]++] : registers[register]);
                    }
                }
            } else if (bytes.length == 3 + length) {
                command.clear();
                for (int i = 0; i < length; i++) {
                    store(register, bytes[3 + i]);
                }
            }
        }

        private void store(int register, int value) {
            if (register == 0x00) {
                fifo[registers[0x0D]++] = value;
            } else if (register == 0x12) {
                registers[0x12] &= ~value;
            } else {
                registers[register] = value;
                if (register == 0x01 && (value & 0x07) == 0x03) {
                    transmitted = Arrays.copyOf(fifo, registers[0x22]);
                    registers[0x12] |= 0x08;
                }
            }
        }
    }
}
