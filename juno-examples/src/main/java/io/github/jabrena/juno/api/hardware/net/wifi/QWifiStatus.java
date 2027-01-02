package io.github.jabrena.juno.api.hardware.net.wifi;

import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;

/**
 * The UNO Q's {@link WifiStatus}: the board's Linux side joins the network and keeps the credentials, so this program has
 * none and only starts the bridge to Linux. {@link Wifi#status} then says that the bridge runs, not that Linux is online,
 * so the program first opens one TCP connection to a public server ({@code 1.1.1.1}, port 443, without sending anything)
 * and reports whether it worked. After that it prints the status once a second at 115200 baud.
 *
 * @since 0.3.0
 */
@Board(ArduinoUnoQBoard.class)
public final class QWifiStatus {
    private static final Wifi WIFI = MCU.getWifi();
    private static final int HTTPS_PORT = 443;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Serial.println("Starting the bridge to Linux");
        WIFI.begin("", "");
        Serial.println(online() ? "Linux is online" : "Linux is not online");

        while (true) {
            Serial.print("WiFi status: ");
            Serial.println(WIFI.status());
            Delay.millis(1000);
        }
    }

    private static boolean online() {
        try (Socket socket = new Socket(InetAddress.getByAddress(new byte[] {1, 1, 1, 1}), HTTPS_PORT)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
