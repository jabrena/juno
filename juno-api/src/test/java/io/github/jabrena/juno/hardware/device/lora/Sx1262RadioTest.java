package io.github.jabrena.juno.hardware.device.lora;

import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.spi.Spi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Sx1262Radio")
class Sx1262RadioTest {
    private static final int NSS = 5;
    private static final int RESET = 3;
    private static final int BUSY = 6;

    @Test
    @DisplayName("Starts the radio in LoRa mode with its TCXO, RF switch, frequency and RadioLib's private sync word")
    void shouldBeginWithTcxoAndDefaults() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);

        assertThat(radio.begin(868_000)).isTrue();

        assertThat(chip.command(0x97)).startsWith(0x97, 0x06, 0x00, 0x01, 0x40);
        assertThat(chip.command(0x9D)).containsExactly(0x9D, 0x01);
        assertThat(chip.command(0x8A)).containsExactly(0x8A, 0x01);
        assertThat(chip.command(0x98)).containsExactly(0x98, 0xD7, 0xDB);
        assertThat(chip.command(0x86)).containsExactly(0x86, 0x36, 0x40, 0x00, 0x00);
        assertThat(chip.command(0x8B)).containsExactly(0x8B, 9, 0x04, 3, 0);
        assertThat(chip.command(0x8E)).containsExactly(0x8E, 14, 0x04);
        assertThat(chip.register(0x0740)).isEqualTo(0x14);
        assertThat(chip.register(0x0741)).isEqualTo(0x24);
        assertThat(chip.register(0x08E7)).isEqualTo(0x38);
        assertThat(chip.register(0x08D8) & 0x1E).isEqualTo(0x1E);
        assertThat(chip.register(0x0736) & 0x04).isEqualTo(0x04);
        assertThat(chip.register(0x0889) & 0x04).isEqualTo(0x04);
        assertThat(chip.resetPulsed).isTrue();
        assertThat(chip.chipSelected).isFalse();
    }

    @Test
    @DisplayName("Skips the TCXO command for a crystal-driven radio")
    void shouldBeginWithoutTcxo() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, Sx1262Radio.NO_TCXO);

        assertThat(radio.begin(915_000)).isTrue();

        assertThat(chip.commands).noneMatch(command -> command.get(0) == 0x97);
        assertThat(chip.command(0x98)).containsExactly(0x98, 0xE1, 0xE9);
    }

    @Test
    @DisplayName("Reports no radio when nothing answers with the SX126x reset sync word, or BUSY never falls")
    void shouldFailWithoutRadio() {
        FakeSx1262 absent = new FakeSx1262();
        absent.registers[0x0740] = 0;
        FakeSx1262 stuck = new FakeSx1262();
        stuck.busy = true;
        FakeSx1262 wrongLsb = new FakeSx1262();
        wrongLsb.registers[0x0741] = 0;

        assertThat(new Sx1262Radio(absent, absent, NSS, RESET, BUSY, 3_000).begin(868_000)).isFalse();
        assertThat(new Sx1262Radio(wrongLsb, wrongLsb, NSS, RESET, BUSY, 3_000).begin(868_000)).isFalse();
        assertThat(new Sx1262Radio(stuck, stuck, NSS, RESET, BUSY, 3_000).begin(868_000)).isFalse();
    }

    @Test
    @DisplayName("Sends a payload through the buffer and waits for TX done")
    void shouldSendPayload() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);

        assertThat(radio.send(new byte[] {'J', 'U', 'N', 'O'}, 4)).isTrue();

        assertThat(chip.transmitted).containsExactly((int) 'J', (int) 'U', (int) 'N', (int) 'O');
        assertThat(chip.command(0x8C)).containsExactly(0x8C, 0, 8, 0, 4, 1, 0);
        assertThat(chip.irq).isZero();
    }

    @Test
    @DisplayName("Refuses a payload longer than the buffer, the array or negative, and fails while BUSY is stuck")
    void shouldRejectBadPayloads() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);

        assertThat(radio.send(new byte[300], 256)).isFalse();
        assertThat(radio.send(new byte[2], 3)).isFalse();
        assertThat(radio.send(new byte[2], -1)).isFalse();
        chip.busy = true;
        assertThat(radio.send(new byte[2], 2)).isFalse();
        assertThat(radio.receive(new byte[4])).isEqualTo(-1);
    }

    @Test
    @DisplayName("Receives a packet with its RSSI and SNR, truncating it to the caller's buffer")
    void shouldReceivePacket() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);
        radio.startReceiving();
        assertThat(chip.command(0x82)).containsExactly(0x82, 0xFF, 0xFF, 0xFF);
        assertThat(radio.receive(new byte[8])).isEqualTo(-1);

        chip.deliver(new byte[] {'h', 'e', 'l', 'l', 'o'}, 180, -22);
        byte[] small = new byte[3];

        assertThat(radio.receive(small)).isEqualTo(3);
        assertThat(small).containsExactly('h', 'e', 'l');
        assertThat(radio.lastRssi()).isEqualTo(-90);
        assertThat(radio.lastSnr()).isEqualTo(-5);
        assertThat(radio.receive(small)).isEqualTo(-1);
    }

    @Test
    @DisplayName("Drops a packet with a CRC or header error")
    void shouldDropDamagedPacket() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);
        chip.deliver(new byte[] {1, 2}, 100, 20);
        chip.irq |= 0x0040;

        assertThat(radio.receive(new byte[4])).isEqualTo(-1);
        assertThat(chip.irq).isZero();
    }

    @Test
    @DisplayName("Reads the channel's instantaneous RSSI")
    void shouldReadCurrentRssi() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);
        chip.rssiInstant = 194;

        assertThat(radio.currentRssi()).isEqualTo(-97);
    }

    @Test
    @DisplayName("Validates modem settings and turns on low-data-rate optimization for long symbols")
    void shouldSetModem() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);

        assertThat(radio.setModem(125_000, 12, 5, 20, 0x34)).isTrue();
        assertThat(chip.command(0x8B)).containsExactly(0x8B, 12, 0x04, 1, 1);
        assertThat(chip.register(0x0740)).isEqualTo(0x34);
        assertThat(chip.register(0x0741)).isEqualTo(0x44);
        assertThat(radio.setModem(500_000, 7, 8, 8, 0x12)).isTrue();
        assertThat(chip.register(0x0889) & 0x04).isZero();

        assertThat(radio.setModem(100_000, 7, 5, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 4, 5, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 13, 5, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 4, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 9, 8, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 5, 0, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 5, 0x10000, 0x12)).isFalse();
        assertThat(radio.setModem(125_000, 7, 5, 8, 0x100)).isFalse();
    }

    @Test
    @DisplayName("Calibrates the image for each band and limits the power to the SX1262's range")
    void shouldTuneBandsAndPower() {
        FakeSx1262 chip = new FakeSx1262();
        Sx1262Radio radio = new Sx1262Radio(chip, chip, NSS, RESET, BUSY, 3_000);
        radio.begin(868_000);

        radio.setFrequency(780_000);
        assertThat(chip.command(0x98)).containsExactly(0x98, 0xC1, 0xC5);
        radio.setFrequency(490_000);
        assertThat(chip.command(0x98)).containsExactly(0x98, 0x75, 0x81);
        radio.setFrequency(433_000);
        assertThat(chip.command(0x98)).containsExactly(0x98, 0x6B, 0x6F);

        assertThat(radio.setTxPower(22)).isTrue();
        assertThat(chip.command(0x8E)).containsExactly(0x8E, 22, 0x04);
        assertThat(radio.setTxPower(-9)).isTrue();
        assertThat(radio.setTxPower(23)).isFalse();
        assertThat(radio.setTxPower(-10)).isFalse();
    }

    /** An SX1262 behind SPI and GPIO: registers, the data buffer, IRQ flags and BUSY. */
    private static final class FakeSx1262 implements Spi, Gpio {
        final int[] registers = new int[0x1000];
        final int[] buffer = new int[256];
        final List<List<Integer>> commands = new ArrayList<>();
        final List<Integer> transmitted = new ArrayList<>();
        private final List<Integer> current = new ArrayList<>();
        boolean busy;
        boolean chipSelected;
        boolean resetPulsed;
        int irq;
        int rxLength;
        int rssiRaw;
        int snrRaw;
        int rssiInstant;

        FakeSx1262() {
            registers[0x0740] = 0x14;
            registers[0x0741] = 0x24;
        }

        void deliver(byte[] payload, int rssi, int snr) {
            for (int i = 0; i < payload.length; i++) {
                buffer[0x80 + i] = payload[i] & 0xFF;
            }
            rxLength = payload.length;
            rssiRaw = rssi;
            snrRaw = snr & 0xFF;
            irq |= 0x0002;
        }

        int register(int address) {
            return registers[address];
        }

        /** The last command sent with {@code opcode}, as unsigned bytes. */
        List<Integer> command(int opcode) {
            for (int i = commands.size() - 1; i >= 0; i--) {
                if (commands.get(i).get(0) == opcode) {
                    return commands.get(i);
                }
            }
            throw new AssertionError("no command 0x" + Integer.toHexString(opcode));
        }

        @Override
        public void begin() {
        }

        @Override
        public void setClock(int frequencyHz) {
        }

        @Override
        public int transfer(int value) {
            int position = current.size();
            current.add(value & 0xFF);
            int opcode = current.get(0);
            return switch (opcode) {
                case 0x1D -> position >= 4 ? registers[address() + position - 4] : 0;
                case 0x12 -> position == 2 ? irq >>> 8 : position == 3 ? irq & 0xFF : 0;
                case 0x13 -> position == 2 ? rxLength : position == 3 ? 0x80 : 0;
                case 0x14 -> position == 2 ? rssiRaw : position == 3 ? snrRaw : 0;
                case 0x15 -> position == 2 ? rssiInstant : 0;
                case 0x1E -> position >= 3 ? buffer[(current.get(1) + position - 3) & 0xFF] : 0;
                default -> 0;
            };
        }

        @Override
        public void transfer(byte[] data, int length) {
            for (int i = 0; i < length; i++) {
                data[i] = (byte) transfer(data[i]);
            }
        }

        @Override
        public void write(byte[] data, int length) {
            for (int i = 0; i < length; i++) {
                transfer(data[i]);
            }
        }

        private int address() {
            return (current.get(1) << 8) | current.get(2);
        }

        private void execute() {
            if (current.isEmpty()) {
                return;
            }
            int opcode = current.get(0);
            if (opcode == 0x0D) {
                for (int i = 3; i < current.size(); i++) {
                    registers[address() + i - 3] = current.get(i);
                }
            } else if (opcode == 0x02) {
                irq &= ~((current.get(1) << 8) | current.get(2));
            } else if (opcode == 0x0E) {
                transmitted.clear();
                for (int i = 2; i < current.size(); i++) {
                    buffer[current.get(1) + i - 2] = current.get(i);
                    transmitted.add(current.get(i));
                }
            } else if (opcode == 0x83) {
                irq |= 0x0001;
            }
            commands.add(List.copyOf(current));
            current.clear();
        }

        @Override
        public void pinMode(int pin, int mode) {
        }

        @Override
        public void digitalWrite(int pin, boolean high) {
            if (pin == NSS) {
                if (high && chipSelected) {
                    execute();
                }
                chipSelected = !high;
            } else if (pin == RESET && !high) {
                resetPulsed = true;
            }
        }

        @Override
        public boolean digitalRead(int pin) {
            return pin == BUSY && busy;
        }

        @Override
        public int analogRead(int pin) {
            return 0;
        }

        @Override
        public int pulseIn(int pin, boolean high, int timeoutMicros) {
            return 0;
        }

        @Override
        public void analogWrite(int pin, int value) {
        }

        @Override
        public void toggle(int pin) {
        }

        @Override
        public int getBuiltinLed() {
            return 0;
        }

        @Override
        public int digitalPin(String name) {
            return 0;
        }

        @Override
        public int analogPin(String name) {
            return 0;
        }

        @Override
        public int getInput() {
            return 0;
        }

        @Override
        public int getOutput() {
            return 1;
        }

        @Override
        public int getInputPullup() {
            return 2;
        }
    }
}
