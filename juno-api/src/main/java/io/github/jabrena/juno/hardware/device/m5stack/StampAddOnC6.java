package io.github.jabrena.juno.hardware.device.m5stack;

import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothHidHost;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothLe;
import io.github.jabrena.juno.hardware.internal.NativeStampAddOnC6;
import io.github.jabrena.juno.hardware.internal.NativeWifi;
import io.github.jabrena.juno.hardware.net.BluetoothLe;
import io.github.jabrena.juno.hardware.net.Wifi;

/**
 * M5Stack's <a href="https://docs.m5stack.com/en/stamp/Stamp-AddOn_C6_For_P4">Stamp-AddOn C6 For P4</a>, the ESP32-C6
 * that gives the CoreP4X its 2.4 GHz Wi-Fi. The ESP32-P4 has no radio of its own, so
 * {@link io.github.jabrena.juno.hardware.MCU#getWifi()} is rejected on that board, and a program takes its {@link Wifi}
 * from this add-on instead. Sockets, SNTP, HTTP and HTTPS then work as on the boards with an onboard radio; without
 * this class in the program they are rejected when it is built. The add-on also scans for Bluetooth LE devices, through
 * {@link #getBluetoothLe()}.
 *
 * <pre>
 *    CoreP4X               Stamp-AddOn C6
 *   +-------------+
 *   | G43  CLK    |------ SDIO CLK
 *   | G44  CMD    |------ SDIO CMD
 *   | G45 to G48  |------ SDIO D0 to D3
 *   | G42         |------ reset
 *   +-------------+
 * </pre>
 *
 * <p>Create it once, at startup. {@link #begin()} is optional, because the first {@link Wifi} call starts the add-on, but
 * it tells a missing add-on apart from a missing network:
 *
 * <pre>{@code
 * StampAddOnC6 addOn = new StampAddOnC6();
 * if (!addOn.begin()) {
 *     Serial.println("no Stamp-AddOn C6");
 * }
 * Wifi wifi = addOn.getWifi();
 * }</pre>
 *
 * @since 0.3.0
 */
public final class StampAddOnC6 {

    /** The add-on fitted to the CoreP4X's Stamp socket. */
    public StampAddOnC6() {
    }

    /**
     * Resets and starts the add-on, unless it is already running. It takes two to three seconds.
     *
     * @return whether the add-on answered; when it did not, the board keeps running and the next call tries again
     */
    public boolean begin() {
        return NativeStampAddOnC6.begin();
    }

    /**
     * The add-on's Wi-Fi radio. While the add-on does not answer, {@link Wifi#status()} is
     * {@link Wifi#STATUS_NO_SHIELD} and {@link Wifi#scanNetworks()} returns a negative value.
     */
    public Wifi getWifi() {
        return NativeWifi.wifi();
    }

    /**
     * The add-on's Bluetooth LE radio, which can only list the devices around it: {@link BluetoothLe#scan} and the
     * {@code scanned*} methods. The compiler rejects connecting and advertising. While the add-on does not answer,
     * {@link BluetoothLe#scan} returns {@code -1}. It can be used together with {@link #getWifi()}.
     */
    public BluetoothLe getBluetoothLe() {
        return NativeBluetoothLe.bluetoothLe();
    }

    /**
     * The add-on's Bluetooth LE radio as the host of an input device, such as a joystick. While the add-on does not
     * answer, {@link BluetoothHidHost#connect} returns {@code false}.
     */
    public BluetoothHidHost getBluetoothHidHost() {
        return NativeBluetoothHidHost.bluetoothHidHost();
    }
}
