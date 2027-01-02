package io.github.jabrena.juno.api.hardware.device.grove.sensors;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveDht11;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints temperature and humidity every two seconds from a Grove Temperature &amp; Humidity Sensor v1.2 (DHT11) on the
 * D5 socket of a Grove Base Hat for Raspberry Pi, stacked on a Portenta Hat Carrier with a Portenta H7.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatDht11 {
    private static final int TEMPERATURE = 0;
    private static final int HUMIDITY = 1;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveDht11 dht11 = new GroveDht11(hat.getD5());
        float[] sample = new float[dht11.sampleSize()];
        while (true) {
            dht11.fetchSample(sample, 0);
            // A failed read leaves NaN, the only value not equal to itself.
            if (sample[TEMPERATURE] == sample[TEMPERATURE]) {
                Serial.print("DHT11 temperature C: ");
                Serial.print((int) sample[TEMPERATURE]);
                Serial.print("  humidity %: ");
                Serial.println((int) (sample[HUMIDITY] * 100f + 0.5f));
            } else {
                Serial.println("DHT11 read failed");
            }
            Delay.millis(2000);
        }
    }
}
