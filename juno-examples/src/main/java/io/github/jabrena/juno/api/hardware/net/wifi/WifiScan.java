package io.github.jabrena.juno.api.hardware.net.wifi;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Wi-Fi networks the board hears, with signal strength, channel, band, security and whether
 * {@link Wifi#begin} can join them, then joins the network named by
 * {@code wifi.ssid} in the secret store. Every Juno board's radio is 2.4 GHz only, so a network that exists only on
 * 5 GHz is never listed, and joining it ends in {@link Wifi#STATUS_SSID_NOT_FOUND}: the example then says so, since a
 * router usually offers the same network on 2.4 GHz under a name without the {@code _5G} suffix.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class, ArduinoNanoEsp32Board.class,
        AiThinkerEsp32CamBoard.class, M5StackCardputerBoard.class, LilygoTDisplayS3Board.class,
        RaspberryPico2WifiBoard.class, M5StackChainCaptainBoard.class})
public final class WifiScan {
    private static final Wifi WIFI = MCU.getWifi();
    private static final byte[] NAME = new byte[32];
    private static final String[] SECURITY = {" security=open", " security=personal", " security=enterprise",
        " security=unknown"};

    private WifiScan() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        SecretStore store = MCU.getSecretStore();
        while (true) {
            scan();
            join(store);
            Delay.millis(15_000);
        }
    }

    private static void scan() {
        int count = WIFI.scanNetworks();
        Serial.print("scan networks=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            Serial.print("  ");
            printName(WIFI.scannedSsid(index, NAME));
            Serial.print(" rssi=");
            Serial.print(WIFI.scannedRssi(index));
            Serial.print(" channel=");
            Serial.print(WIFI.scannedChannel(index));
            Serial.print(WIFI.scannedBand(index) == Wifi.BAND_5_GHZ ? " band=5GHz" : " band=2.4GHz");
            Serial.print(SECURITY[WIFI.scannedSecurity(index)]);
            Serial.println(WIFI.scannedJoinable(index) ? " joinable=yes" : " joinable=no");
        }
    }

    private static void printName(int length) {
        if (length == 0) {
            Serial.print("(hidden)");
        }
        for (int i = 0; i < length; i++) {
            Serial.write(NAME[i] & 0xFF);
        }
    }

    private static void join(SecretStore store) {
        WIFI.begin(store.getString("wifi.ssid"), store.getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && WIFI.status() != Wifi.STATUS_SSID_NOT_FOUND
                && attempts < 20) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        int status = WIFI.status();
        if (status == Wifi.STATUS_CONNECTED) {
            Serial.println("wifi connected");
        } else if (status == Wifi.STATUS_SSID_NOT_FOUND) {
            Serial.println("wifi network not heard on 2.4 GHz: it may be 5 GHz only (try the name without _5G), "
                    + "out of range, or misspelled");
        } else {
            Serial.print("wifi connection failed status=");
            Serial.println(status);
        }
    }
}
