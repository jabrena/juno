package io.github.jabrena.juno.api.remote.mouldking;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.remote.mouldking.MKChannel;
import io.github.jabrena.juno.remote.mouldking.MKMotor;
import io.github.jabrena.juno.remote.mouldking.MKPort;
import io.github.jabrena.juno.remote.mouldking.RemoteMouldKing40;
import io.github.jabrena.juno.util.Delay;

/**
 * Drives a Mould King 4.0 hub from a Portenta H7 over Bluetooth LE advertising, nothing else: switch the hub on, then
 * the board broadcasts the connect telegram for two seconds and loops motor A forward, stop, backward, stop and motor
 * D right, stop, left, stop, printing each step over Serial at 115200 baud.
 *
 * @since 0.3.0
 */
@Board(ArduinoPortentaH7Board.class)
public final class PortentaMouldKing {
    private static final int APP_ID = 0x4A55;
    private static final int CONNECT_MILLIS = 2000;
    private static final int STEP_MILLIS = 1500;

    private PortentaMouldKing() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);
        Serial.println("Portenta Mould King test");
        RemoteMouldKing40 hub = new RemoteMouldKing40(MCU.getBluetoothLe(), APP_ID);
        MKMotor drive = new MKMotor(hub, MKChannel.CHANNEL_1, MKPort.A);
        MKMotor steer = new MKMotor(hub, MKChannel.CHANNEL_1, MKPort.D);
        Serial.println("connect telegram...");
        boolean advertising = hub.connect();
        Serial.print("advertising: ");
        Serial.println(advertising ? "yes" : "no");
        Delay.millis(CONNECT_MILLIS);
        hub.stopAll();
        Serial.println("connected");
        while (true) {
            step("A forward", drive, 1);
            step("A stop", drive, 0);
            step("A backward", drive, -1);
            step("A stop", drive, 0);
            step("D right", steer, 1);
            step("D stop", steer, 0);
            step("D left", steer, -1);
            step("D stop", steer, 0);
        }
    }

    private static void step(String name, MKMotor motor, int direction) {
        Serial.println(name);
        if (direction > 0) {
            motor.forward();
        } else if (direction < 0) {
            motor.backward();
        } else {
            motor.stop();
        }
        Delay.millis(STEP_MILLIS);
    }
}
