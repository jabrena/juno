package io.github.jabrena.juno.api.hardware.net.wifi;


import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Minimal WiFi connectivity probe for the experimental {@code Thumb2AsmBackend}. Connects using
 * credentials from the board's secret store and prints
 * {@link Wifi#status} once a second, so a connection attempt is observable over serial even while it
 * has not yet reached {@link Wifi#STATUS_CONNECTED} (unlike {@code MadridWeather}, which prints
 * nothing until connected).
 *
 * @since 0.1.0
 */
public final class WifiStatus {
    private static final Wifi WIFI = MCU.getWifi();

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Serial.println("Starting WiFi");
        WIFI.begin(
            MCU.getSecretStore().getString("wifi.ssid"),
            MCU.getSecretStore().getString("wifi.password"));

        while (true) {
            Serial.println("WiFi status: " + WIFI.status());
            Delay.millis(1000);
        }
    }
}
