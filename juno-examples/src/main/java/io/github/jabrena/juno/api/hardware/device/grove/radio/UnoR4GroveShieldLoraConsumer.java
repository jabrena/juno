package io.github.jabrena.juno.api.hardware.device.grove.radio;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseShield;
import io.github.jabrena.juno.hardware.device.grove.radio.GroveLoraRadio;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * The consumer half of a LoRa link: a Grove LoRa Radio 868 MHz on the UART socket (D0/D1) of a Grove Base Shield on
 * an UNO R4 WiFi listens continuously and prints every packet it receives, with its signal strength and
 * signal-to-noise ratio, on the console. {@link PortentaGroveHatLoraProducer} sends them. Every 10 seconds without a
 * packet it prints the channel's noise floor and the radio's version register, to show the module still answers.
 *
 * <p>Unplug the module from the UART socket before flashing: while it drives D0, the UNO R4 WiFi's bootloader does
 * not answer and the upload fails with "No device found". Plug it back in once the upload has finished.
 *
 * @since 0.3.0
 */
@Board(ArduinoUnoR4WiFiBoard.class)
public final class UnoR4GroveShieldLoraConsumer {
    private static final int FREQUENCY_KHZ = 868_000;
    private static final int POLL_MILLIS = 20;
    private static final int IDLE_REPORT_POLLS = 500;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseShield shield = new GroveBaseShield();
        GroveLoraRadio radio = new GroveLoraRadio(shield.getUart());
        byte[] received = new byte[GroveLoraRadio.MAX_PAYLOAD];
        while (!radio.begin(FREQUENCY_KHZ)) {
            Serial.print("LoRa consumer: radio not answering, version: ");
            Serial.println(radio.version());
            Delay.millis(2000);
        }
        Serial.print("LoRa consumer listening at 868 MHz, version: ");
        Serial.println(radio.version());

        int packets = 0;
        int idlePolls = 0;
        radio.startReceiving();
        while (true) {
            int length = radio.receive(received);
            if (length >= 0) {
                packets++;
                Serial.print("LoRa consumer received #");
                Serial.print(packets);
                Serial.print(": ");
                for (int i = 0; i < length; i++) {
                    Serial.write(received[i]);
                }
                Serial.print("  (");
                Serial.print(length);
                Serial.print(" bytes, rssi ");
                Serial.print(radio.lastRssi());
                Serial.print(" dBm, snr ");
                Serial.print(radio.lastSnr());
                Serial.println(" dB)");
                idlePolls = 0;
            } else if (++idlePolls == IDLE_REPORT_POLLS) {
                Serial.print("LoRa consumer waiting, noise floor ");
                Serial.print(radio.currentRssi());
                Serial.print(" dBm, version ");
                Serial.println(radio.version());
                idlePolls = 0;
            }
            Delay.millis(POLL_MILLIS);
        }
    }
}
