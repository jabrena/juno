package io.github.jabrena.juno.api.hardware.device.grove.sensors;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveAs5600;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints, every half second, the angle and the turned degrees of a Grove 12-bit Magnetic Rotary Position Sensor
 * (AS5600) in an I2C socket of a Grove Base Hat for Raspberry Pi, stacked on a Portenta Hat Carrier with a Portenta H7.
 * Turn the magnet over the chip to see both change.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatAs5600 {

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveAs5600 encoder = new GroveAs5600(hat.getI2c());
        encoder.resetTachoCount();
        while (true) {
            if (encoder.isConnected()) {
                Serial.print("AS5600 angle: ");
                Serial.print(encoder.angle());
                Serial.print("/4096  turned: ");
                Serial.print(encoder.getTachoCount());
                Serial.print(" deg  magnet: ");
                Serial.print(encoder.isMagnetDetected() ? "yes" : "no");
                Serial.print("  agc: ");
                Serial.println(encoder.automaticGain());
            } else {
                Serial.println("AS5600 not answering at 0x36");
            }
            Delay.millis(500);
        }
    }
}
