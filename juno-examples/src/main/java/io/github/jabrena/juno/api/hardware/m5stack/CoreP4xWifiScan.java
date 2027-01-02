package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Lists the Wi-Fi networks the CoreP4X hears through its Stamp-AddOn C6, or reports that the add-on is missing.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xWifiScan {
    private static final byte[] NAME = new byte[32];

    private CoreP4xWifiScan() {
    }

    /** Scans every ten seconds; a missing add-on is only reported, and looked for again. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        StampAddOnC6 addOn = new StampAddOnC6();
        Wifi wifi = addOn.getWifi();
        while (true) {
            if (addOn.begin()) {
                report(wifi, wifi.scanNetworks());
            } else {
                Serial.println("Stamp-AddOn C6: no answer");
            }
            Delay.millis(10_000);
        }
    }

    private static void report(Wifi wifi, int count) {
        Serial.print("Wi-Fi scan networks=");
        Serial.println(count);
        for (int index = 0; index < count; index++) {
            int length = wifi.scannedSsid(index, NAME);
            Serial.print("  #");
            Serial.print(index + 1);
            Serial.print(' ');
            if (length == 0) {
                Serial.print("(hidden)");
            }
            for (int character = 0; character < length; character++) {
                Serial.write(NAME[character] & 0xFF);
            }
            Serial.print(" rssi=");
            Serial.print(wifi.scannedRssi(index));
            Serial.print(" channel=");
            Serial.println(wifi.scannedChannel(index));
        }
    }
}
