package io.github.jabrena.juno.api.hardware.net.udp;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.time.LocalDateTime;

/**
 * Prints UTC from {@link LocalDateTime#now()} every ten seconds at 115200 baud. Joins Wi-Fi with
 * credentials from the board's secret store; the clock synchronizes over SNTP with the default
 * {@code pool.ntp.org} host and port 123.
 *
 * @since 0.1.0
 */
@Board({
    ArduinoUnoR4WiFiBoard.class,
    ArduinoNanoEsp32Board.class,
    ArduinoPortentaH7Board.class,
    AiThinkerEsp32CamBoard.class,
    M5StackCardputerBoard.class,
    LilygoTDisplayS3Board.class
})
public final class SntpTime {
    private static final Wifi WIFI = MCU.getWifi();

    private static final int MAX_CONNECTION_ATTEMPTS = 30;

    private SntpTime() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        if (WIFI.status() != Wifi.STATUS_CONNECTED) {
            Serial.println("wifi connection failed");
            return;
        }
        Serial.println("wifi connected");

        while (true) {
            LocalDateTime now = LocalDateTime.now();
            if (now.equals(LocalDateTime.MIN)) {
                Serial.println("sntp unavailable");
            } else {
                Serial.println(now.toString());
            }
            Delay.millis(10000);
        }
    }
}
