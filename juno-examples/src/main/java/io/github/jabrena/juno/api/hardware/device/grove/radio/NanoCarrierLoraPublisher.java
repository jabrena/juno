package io.github.jabrena.juno.api.hardware.device.grove.radio;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.carrier.NanoConnectorCarrier;
import io.github.jabrena.juno.hardware.device.grove.radio.GroveLoraRadio;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * A LoRa publisher for the Cardputer's {@code CapLora1262SkyRadar}: a Grove LoRa Radio 868 MHz on the UART socket
 * of a Nano Connector Carrier, under a Nano ESP32. Every 20 seconds it broadcasts {@code NANO#<n> <uptime>s}, which
 * the Cardputer shows as the last packet heard; between broadcasts it listens and prints the Cardputer's
 * {@code JUNO,...} beacons, with their signal strength, on the console.
 *
 * <p>The two radios differ (an SX1276 behind the Grove module's UART bridge, an SX1262 on the Cap), so this side
 * sets the Cap's modulation, 125 kHz, spreading factor 9, coding rate 4/7, an 8-symbol preamble and sync word 0x12,
 * and sends raw payloads, without the RadioHead header the Grove driver adds by default. A 20-byte packet is about
 * 0.2 s on air, so one every 20 seconds keeps within the 868 MHz band's 1% duty cycle. Nothing allocates in the loop.
 *
 * @since 0.3.0
 */
@Board(ArduinoNanoEsp32Board.class)
public final class NanoCarrierLoraPublisher {
    private static final int FREQUENCY_KHZ = 868_000;
    private static final int BANDWIDTH_HZ = 125_000;
    private static final int SPREADING_FACTOR = 9;
    private static final int CODING_RATE = 7;
    private static final int PREAMBLE_SYMBOLS = 8;
    private static final int SYNC_WORD = 0x12;
    private static final int PUBLISH_MILLIS = 20_000;
    private static final int POLL_MILLIS = 20;

    private NanoCarrierLoraPublisher() {
    }

    /** Starts the radio with the Cap's modem settings, then publishes and listens forever. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Clock clock = MCU.getClock();
        NanoConnectorCarrier carrier = new NanoConnectorCarrier();
        GroveLoraRadio radio = new GroveLoraRadio(carrier.getUart());
        byte[] packet = new byte[GroveLoraRadio.MAX_RAW_PAYLOAD];
        byte[] message = new byte[32];
        while (!radio.begin(FREQUENCY_KHZ)) {
            Serial.print("LoRa publisher: radio not answering, version: ");
            Serial.println(radio.version());
            Delay.millis(2000);
        }
        radio.setModem(BANDWIDTH_HZ, SPREADING_FACTOR, CODING_RATE, PREAMBLE_SYMBOLS, SYNC_WORD);
        Serial.print("LoRa publisher at 868 MHz SF9, version: ");
        Serial.println(radio.version());

        int published = 0;
        int heard = 0;
        int nextPublish = clock.millis();
        radio.startReceiving();
        while (true) {
            int length = radio.receiveRaw(packet);
            if (length >= 0) {
                heard++;
                Serial.print("LoRa publisher heard #");
                Serial.print(heard);
                Serial.print(": ");
                for (int i = 0; i < length; i++) {
                    Serial.write(packet[i]);
                }
                Serial.print("  (rssi ");
                Serial.print(radio.lastRssi());
                Serial.print(" dBm, snr ");
                Serial.print(radio.lastSnr());
                Serial.println(" dB)");
            }
            int now = clock.millis();
            if (now - nextPublish >= 0) {
                int size = compose(message, published, now / 1000);
                boolean sent = radio.sendRaw(message, size);
                radio.startReceiving();
                Serial.print("LoRa publisher sent ");
                for (int i = 0; i < size; i++) {
                    Serial.write(message[i]);
                }
                Serial.println(sent ? "  ok" : "  FAILED");
                published++;
                nextPublish = now + PUBLISH_MILLIS;
            }
            Delay.millis(POLL_MILLIS);
        }
    }

    /** Writes {@code NANO#<number> <seconds>s} into {@code message} and returns its length. */
    private static int compose(byte[] message, int number, int seconds) {
        message[0] = 'N';
        message[1] = 'A';
        message[2] = 'N';
        message[3] = 'O';
        message[4] = '#';
        int length = appendInt(message, 5, number);
        message[length++] = ' ';
        length = appendInt(message, length, seconds);
        message[length++] = 's';
        return length;
    }

    private static int appendInt(byte[] buffer, int at, int value) {
        int position = at;
        int divisor = 1;
        while (value / divisor >= 10) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            buffer[position++] = (byte) ('0' + value / divisor % 10);
        }
        return position;
    }
}
