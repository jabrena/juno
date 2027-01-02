package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.net.Wifi;

/**
 * The board's {@link Wifi}: each method is a Wi-Fi intrinsic the compiler lowers to the board's networking library,
 * so it has no Java body and cannot run, or be mocked, on a desktop JVM. Mock {@link Wifi} instead.
 *
 * @since 0.1.0
 */
public final class NativeWifi implements Wifi {
    /** The board's onboard Wi-Fi radio: the only instance. */
    public static final NativeWifi INSTANCE;

    /**
     * What {@link io.github.jabrena.juno.hardware.MCU#getWifi()} and
     * {@link io.github.jabrena.juno.hardware.MCU#getWifi()} return: the board's radio, unless a
     * whole-program emulator in a test replaced it.
     */
    private static Wifi wifi;

    static {
        INSTANCE = new NativeWifi();
        wifi = INSTANCE;
    }

    private NativeWifi() {
    }

    /** The radio {@code MCU} hands out. */
    public static Wifi wifi() {
        return wifi;
    }

    /**
     * Makes MCU hand out {@code replacement}: for a
     * whole-program emulator in a test, never on the board.
     */
    public static void setWifi(Wifi replacement) {
        wifi = replacement;
    }

    @Override
    public native void begin(String ssid, String password);

    @Override
    public native void beginAP(String ssid, String password);

    @Override
    public native void endAP();

    @Override
    public native int status();

    @Override
    public native void localIP(int[] octets);

    @Override
    public native void gatewayIP(int[] octets);

    @Override
    public native void macAddress(int[] octets);

    @Override
    public native int scanNetworks();

    @Override
    public int scannedSsid(int index, byte[] name) {
        return scannedSsid(index, name, name.length);
    }

    /** Copies at most {@code capacity} bytes of the scanned network's name: the native side cannot see the length. */
    private static native int scannedSsid(int index, byte[] name, int capacity);

    @Override
    public native int scannedRssi(int index);

    @Override
    public native int scannedChannel(int index);

    @Override
    public native int scannedBand(int index);

    @Override
    public native int scannedSecurity(int index);

    @Override
    public native boolean scannedJoinable(int index);
}
