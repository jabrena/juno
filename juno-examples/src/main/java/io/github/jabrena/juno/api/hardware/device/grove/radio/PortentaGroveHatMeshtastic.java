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
 * Listens to the Meshtastic mesh around it with a Grove LoRa Radio 868 MHz on the UART socket of a Grove Base Hat for
 * Raspberry Pi, stacked on a Portenta Hat Carrier with a Portenta H7, and prints the clear-text header of every
 * packet it hears. It only receives: it never transmits on the community's channel.
 *
 * <p>Meshtastic's EU_868 region with the default LongFast preset is 869.525 MHz, 250 kHz bandwidth, spreading factor
 * 11, coding rate 4/5, a 16-symbol preamble and sync word 0x2B. Each packet starts with a 16-byte header, little-endian:
 *
 * <pre>
 *   0  destination node (0xFFFFFFFF = broadcast)    12  flags: hop limit (bits 0-2), want ack (3),
 *   4  sender node, shown by the apps as !xxxxxxxx           via MQTT (4), hop start (bits 5-7)
 *   8  packet id                                    13  channel hash (LongFast with the default key: 0x08)
 *                                                   14  next hop, 15  relay node
 * </pre>
 *
 * <p>The rest is the payload, AES-CTR encrypted with the channel key, which this example does not decrypt. About
 * every 30 seconds it also prints the lowest and highest signal strength it sampled on the channel: the lowest is the
 * noise floor, and a highest well above it means something transmitted on the frequency, decoded or not.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatMeshtastic {
    private static final int FREQUENCY_KHZ = 869_525;
    private static final int BANDWIDTH_HZ = 250_000;
    private static final int SPREADING_FACTOR = 11;
    private static final int CODING_RATE = 5;
    private static final int PREAMBLE_SYMBOLS = 16;
    private static final int SYNC_WORD = 0x2B;
    private static final int HEADER_LENGTH = 16;
    private static final int BROADCAST = 0xFFFFFFFF;
    private static final int POLL_MILLIS = 20;
    private static final int POLLS_PER_HEARTBEAT = 1500;
    private static final char[] HEX = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'};

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveLoraRadio radio = new GroveLoraRadio(hat.getUart());
        byte[] packet = new byte[256];
        while (!radio.begin(FREQUENCY_KHZ)) {
            Serial.print("LoRa radio not answering, version: ");
            Serial.println(radio.version());
            Delay.millis(2000);
        }
        radio.setModem(BANDWIDTH_HZ, SPREADING_FACTOR, CODING_RATE, PREAMBLE_SYMBOLS, SYNC_WORD);
        radio.startReceiving();
        Serial.println("Meshtastic listener on EU_868 LongFast, 869.525 MHz");

        int heard = 0;
        int polls = 0;
        int quietest = Integer.MAX_VALUE;
        int loudest = Integer.MIN_VALUE;
        while (true) {
            int rssi = radio.currentRssi();
            if (rssi != Integer.MIN_VALUE) {
                quietest = Math.min(quietest, rssi);
                loudest = Math.max(loudest, rssi);
            }
            int length = radio.receiveRaw(packet);
            if (length >= HEADER_LENGTH) {
                heard++;
                printPacket(packet, length, radio);
            } else if (length >= 0) {
                Serial.print("Meshtastic short packet, bytes: ");
                Serial.println(length);
            }
            polls++;
            if (polls == POLLS_PER_HEARTBEAT) {
                Serial.print("Meshtastic listening, packets heard: ");
                Serial.print(heard);
                Serial.print("  channel rssi min ");
                Serial.print(quietest);
                Serial.print(" max ");
                Serial.print(loudest);
                Serial.println(" dBm");
                polls = 0;
                quietest = Integer.MAX_VALUE;
                loudest = Integer.MIN_VALUE;
            }
            Delay.millis(POLL_MILLIS);
        }
    }

    private static void printPacket(byte[] packet, int length, GroveLoraRadio radio) {
        int destination = littleEndian(packet, 0);
        int flags = packet[12] & 0xFF;
        Serial.print("Meshtastic from !");
        printHex(littleEndian(packet, 4), 8);
        Serial.print(destination == BROADCAST ? " to all" : " to !");
        if (destination != BROADCAST) {
            printHex(destination, 8);
        }
        Serial.print("  id ");
        printHex(littleEndian(packet, 8), 8);
        Serial.print("  hops ");
        Serial.print(flags & 0x07);
        Serial.print("/");
        Serial.print((flags >>> 5) & 0x07);
        Serial.print("  channel ");
        printHex(packet[13] & 0xFF, 2);
        Serial.print("  bytes ");
        Serial.print(length);
        Serial.print("  rssi ");
        Serial.print(radio.lastRssi());
        Serial.print(" dBm  snr ");
        Serial.print(radio.lastSnr());
        Serial.println(" dB");
    }

    private static int littleEndian(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | (bytes[offset + 1] & 0xFF) << 8 | (bytes[offset + 2] & 0xFF) << 16
                | (bytes[offset + 3] & 0xFF) << 24;
    }

    private static void printHex(int value, int digits) {
        for (int shift = (digits - 1) * 4; shift >= 0; shift -= 4) {
            Serial.write(HEX[(value >>> shift) & 0x0F]);
        }
    }
}
