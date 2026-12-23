package io.github.jabrena.juno.hardware.net;

import io.github.jabrena.juno.hardware.internal.NativeWifi;

/**
 * The board's Wi-Fi radio for whole-program tests: a {@link Wifi} that {@code MCU.getWifi()} returns once
 * {@link #install()} has run. It is always connected, at 192.168.1.2.
 */
public final class EmulatedWifi implements Wifi {
    private static final EmulatedWifi INSTANCE = new EmulatedWifi();
    private static final int[] MAC = {0x02, 0x00, 0x5e, 0x10, 0x00, 0x02};

    private EmulatedWifi() {
    }

    /** Makes {@code MCU.getWifi()} from now on hand out this emulated radio instead of the board's. */
    public static void install() {
        NativeWifi.setWifi(INSTANCE);
    }

    @Override
    public void begin(String ssid, String password) {
    }

    @Override
    public void beginAP(String ssid, String password) {
    }

    @Override
    public void endAP() {
    }

    @Override
    public int status() {
        return STATUS_CONNECTED;
    }

    @Override
    public void localIP(int[] octets) {
        octets[0] = 192;
        octets[1] = 168;
        octets[2] = 1;
        octets[3] = 2;
    }

    @Override
    public void gatewayIP(int[] octets) {
        octets[0] = 192;
        octets[1] = 168;
        octets[2] = 1;
        octets[3] = 1;
    }

    @Override
    public void macAddress(int[] octets) {
        System.arraycopy(MAC, 0, octets, 0, MAC.length);
    }

    /** No network around: the scan finds nothing. */
    @Override
    public int scanNetworks() {
        return 0;
    }

    @Override
    public int scannedSsid(int index, byte[] name) {
        return 0;
    }

    @Override
    public int scannedRssi(int index) {
        return 0;
    }

    @Override
    public int scannedChannel(int index) {
        return 0;
    }

    @Override
    public int scannedBand(int index) {
        return 0;
    }

    @Override
    public int scannedSecurity(int index) {
        return SECURITY_UNKNOWN;
    }

    @Override
    public boolean scannedJoinable(int index) {
        return false;
    }
}
