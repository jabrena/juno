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
 * The producer half of a LoRa link: a Grove LoRa Radio 868 MHz on the UART socket of a Grove Base Hat for Raspberry
 * Pi, stacked on a Portenta Hat Carrier with a Portenta H7, broadcasts {@code Juno #NNNN} every 5 seconds and prints
 * each send on the console. {@link UnoR4GroveShieldLoraConsumer} prints what it hears. A 13-byte packet is about
 * 40 ms on air, well inside the 868 MHz band's 1% duty cycle.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatLoraProducer {
    private static final int FREQUENCY_KHZ = 868_000;
    private static final int SEND_EVERY_MILLIS = 5000;
    private static final int COUNTER_START = 6;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveLoraRadio radio = new GroveLoraRadio(hat.getUart());
        byte[] message = new byte[] {'J', 'u', 'n', 'o', ' ', '#', '0', '0', '0', '0'};
        while (!radio.begin(FREQUENCY_KHZ)) {
            Serial.print("LoRa producer: radio not answering, version: ");
            Serial.println(radio.version());
            Delay.millis(2000);
        }
        Serial.print("LoRa producer ready at 868 MHz, version: ");
        Serial.println(radio.version());

        int count = 0;
        while (true) {
            message[COUNTER_START] = (byte) ('0' + count / 1000 % 10);
            message[COUNTER_START + 1] = (byte) ('0' + count / 100 % 10);
            message[COUNTER_START + 2] = (byte) ('0' + count / 10 % 10);
            message[COUNTER_START + 3] = (byte) ('0' + count % 10);
            boolean sent = radio.send(message, message.length);
            Serial.print("LoRa producer sent: ");
            for (int i = 0; i < message.length; i++) {
                Serial.write(message[i]);
            }
            Serial.println(sent ? "  ok" : "  failed");
            count++;
            Delay.millis(SEND_EVERY_MILLIS);
        }
    }
}
