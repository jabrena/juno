package io.github.jabrena.juno.api.hardware.device.grove.radio;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.radio.GroveLoraRadio;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Broadcasts a numbered LoRa packet every 10 seconds from a Grove LoRa Radio 868 MHz on the UART socket of a Grove
 * Base Hat for Raspberry Pi, stacked on a Portenta Hat Carrier with a Portenta H7, and prints any packet it hears in
 * between. 10 seconds keeps the short packets well inside the 868 MHz band's 1% duty cycle.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatLora {
    private static final int FREQUENCY_KHZ = 868_000;
    private static final int SEND_EVERY_POLLS = 200;
    private static final int POLL_MILLIS = 50;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveLoraRadio radio = new GroveLoraRadio(hat.getUart());
        byte[] message = new byte[] {'J', 'u', 'n', 'o', ' ', '0', '0', '0'};
        byte[] received = new byte[GroveLoraRadio.MAX_PAYLOAD];
        while (!radio.begin(FREQUENCY_KHZ)) {
            Serial.print("LoRa radio not answering, version: ");
            Serial.println(radio.version());
            Delay.millis(2000);
        }
        Serial.print("LoRa radio ready, version: ");
        Serial.println(radio.version());

        int count = 0;
        int polls = SEND_EVERY_POLLS;
        radio.startReceiving();
        while (true) {
            int length = radio.receive(received);
            if (length >= 0) {
                Serial.print("LoRa received ");
                Serial.print(length);
                Serial.print(" bytes  rssi: ");
                Serial.print(radio.lastRssi());
                Serial.print(" dBm  snr: ");
                Serial.print(radio.lastSnr());
                Serial.print(" dB  text: ");
                for (int i = 0; i < length; i++) {
                    Serial.write(received[i]);
                }
                Serial.println("");
            }
            if (polls == SEND_EVERY_POLLS) {
                message[5] = (byte) ('0' + count / 100 % 10);
                message[6] = (byte) ('0' + count / 10 % 10);
                message[7] = (byte) ('0' + count % 10);
                Serial.print("LoRa sent Juno ");
                Serial.print(count);
                Serial.println(radio.send(message, message.length) ? ": ok" : ": failed");
                radio.startReceiving();
                count++;
                polls = 0;
            }
            polls++;
            Delay.millis(POLL_MILLIS);
        }
    }
}
