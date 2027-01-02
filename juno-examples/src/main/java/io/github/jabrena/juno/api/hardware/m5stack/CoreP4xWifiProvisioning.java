package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.net.WifiProvisioner;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Wi-Fi setup from a phone on the CoreP4X, whose radio is the Stamp-AddOn C6: join the access point {@value #AP_SSID}
 * (passphrase {@value #AP_PASSWORD}), open the address printed over Serial at 115200 baud and pick a network. The
 * credentials stay in RAM; the board's secret store is not changed.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xWifiProvisioning {
    private static final String AP_SSID = "Juno-Setup";
    private static final String AP_PASSWORD = "juno1234";

    private CoreP4xWifiProvisioning() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        StampAddOnC6 addOn = new StampAddOnC6();
        while (!addOn.begin()) {
            Serial.println("no Stamp-AddOn C6");
            Delay.millis(5000);
        }
        WifiProvisioner.run(addOn.getWifi(), AP_SSID, AP_PASSWORD);
        while (true) {
            Serial.println("Provisioning done");
            Delay.millis(5000);
        }
    }
}
