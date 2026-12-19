package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/** Scans and prints the Wi-Fi networks visible to the M5Stack Chain Captain. */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainWifiScan {
    private static final Wifi WIFI = MCU.getWifi();
    private static final byte[] NAME = new byte[32];

    private ChainCaptainWifiScan() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        while (true) {
            scan();
            Delay.millis(15_000);
        }
    }

    private static void scan() {
        int count = WIFI.scanNetworks();
        Serial.print("scan networks=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            Serial.print("  ");
            int length = WIFI.scannedSsid(index, NAME);
            if (length == 0) {
                Serial.print("(hidden)");
            }
            for (int character = 0; character < length; character++) {
                Serial.write(NAME[character] & 0xFF);
            }
            Serial.print(" rssi=");
            Serial.print(WIFI.scannedRssi(index));
            Serial.print(" channel=");
            Serial.print(WIFI.scannedChannel(index));
            Serial.println(WIFI.scannedBand(index) == Wifi.BAND_5_GHZ ? " band=5GHz" : " band=2.4GHz");
        }
    }
}
