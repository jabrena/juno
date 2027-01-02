package io.github.jabrena.juno.api.remote.lego.rcx;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.ir.hx.HX53InfraredEmitter;
import io.github.jabrena.juno.hardware.device.ir.hx.HXM121InfraredReceiver;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.remote.lego.rcx.RcxChannel;
import io.github.jabrena.juno.remote.lego.rcx.RcxLink;
import io.github.jabrena.juno.remote.lego.rcx.RcxMotor;
import io.github.jabrena.juno.remote.lego.rcx.RemoteRcx;
import io.github.jabrena.juno.util.Delay;

/**
 * Runs all three RCX outputs, A, B and C, forward at full power for five seconds with the brick's direct motor
 * commands, then stops them and does nothing more, printing each step and the brick's battery voltage over Serial.
 * The RCX needs no program of its own, only to be switched on, and works with LEGO's firmware or Juno's own.
 *
 * <p>Wiring: the IR transmitter module's DAT to pin 3 and the IR receiver module's OUT to pin 2, both with
 * VCC on 5V and GND, pointed at the RCX's IR window. Pick the board with {@code -Djuno.board}.
 *
 * @since 0.1.0
 */
public class RcxDriveABC {
    private static final int RECEIVE_PIN = 2;
    private static final int TRANSMIT_PIN = 3;
    private static final int RUN_SECONDS = 5;
    private static final int START_MILLIS = 2000;
    private static final int RETRY_MILLIS = 1000;

    public static void main(String[] args) {
        RcxLink link = new RcxLink(new HX53InfraredEmitter(TRANSMIT_PIN), new HXM121InfraredReceiver(RECEIVE_PIN), MCU.getClock());
        RemoteRcx remote = new RemoteRcx(link, RcxChannel.CHANNEL_1);
        RcxMotor all = remote.getMotorA().and(remote.getMotorB()).and(remote.getMotorC());
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(START_MILLIS);
        int battery = remote.getBattery().millivolts();
        while (battery < 0) {
            Serial.println("The RCX did not answer: is it on and in range, with the IR receiver wired?");
            Delay.millis(RETRY_MILLIS);
            battery = remote.getBattery().millivolts();
        }
        printBattery(battery);

        Serial.println("A+B+C forward for 5 seconds");
        all.drive(RcxMotor.MAX_LEVEL);
        Delay.seconds(RUN_SECONDS);
        all.drive(0);
        Serial.println("Stopped");
        printBattery(remote.getBattery().millivolts());

        while (true) {
            Delay.seconds(RUN_SECONDS);
        }
    }

    /** Prints the battery voltage in pieces, so no string is allocated. */
    private static void printBattery(int millivolts) {
        Serial.print("RCX battery: ");
        Serial.print(millivolts);
        Serial.println(" mV");
    }
}
