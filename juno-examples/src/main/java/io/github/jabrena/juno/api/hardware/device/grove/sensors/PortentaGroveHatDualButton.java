package io.github.jabrena.juno.api.hardware.device.grove.sensors;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveDualButton;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Prints the state of a Grove Dual Button on the D5 socket of a Grove Base Hat for Raspberry Pi, stacked on a Portenta
 * Hat Carrier with a Portenta H7: a line whenever a button is pressed or released, and the state every two seconds.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaGroveHatDualButton {
    private static final int POLL_MILLIS = 20;
    private static final int POLLS_PER_REPORT = 100;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveDualButton dualButton = new GroveDualButton(hat.getD5(), hat.getD6());
        Button button1 = dualButton.getButton1();
        Button button2 = dualButton.getButton2();
        boolean last1 = false;
        boolean last2 = false;
        int polls = POLLS_PER_REPORT;
        while (true) {
            boolean pressed1 = button1.isPressed();
            boolean pressed2 = button2.isPressed();
            if (pressed1 != last1 || pressed2 != last2 || polls == POLLS_PER_REPORT) {
                Serial.print("Dual Button  button 1: ");
                Serial.print(pressed1 ? "pressed " : "released");
                Serial.print("  button 2: ");
                Serial.println(pressed2 ? "pressed" : "released");
                last1 = pressed1;
                last2 = pressed2;
                polls = 0;
            }
            polls++;
            Delay.millis(POLL_MILLIS);
        }
    }
}
