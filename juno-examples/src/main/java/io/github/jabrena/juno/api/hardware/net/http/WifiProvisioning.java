package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.net.WifiProvisioner;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Wi-Fi setup from a phone instead of build-time credentials: the board opens the access point
 * {@value #AP_SSID} (passphrase {@value #AP_PASSWORD}), and {@link WifiProvisioner} serves a form at the
 * native access-point address and joins the network the user submits, printing the new address over
 * Serial at 115200 baud. On the UNO R4 WiFi build it with {@code -Djuno.Xss=5120 -Djuno.Xmx=4096}, which the server's
 * thread needs.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class})
public final class WifiProvisioning {
    private static final String AP_SSID = "juno";
    private static final String AP_PASSWORD = "juno1234";

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        WifiProvisioner.run(AP_SSID, AP_PASSWORD);
        Serial.println("Provisioning done");
    }
}
