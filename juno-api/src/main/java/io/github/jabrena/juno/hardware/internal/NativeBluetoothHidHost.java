package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;

/**
 * The CoreP4X add-on's {@link BluetoothHidHost}: each method is an intrinsic over the core's BLE library, so it has no
 * Java body and cannot run, or be mocked, on a desktop JVM. Mock {@link BluetoothHidHost} instead.
 */
public final class NativeBluetoothHidHost implements BluetoothHidHost {
    private static final BluetoothHidHost INSTANCE = new NativeBluetoothHidHost();

    private NativeBluetoothHidHost() {
    }

    /** The board's only host. */
    public static BluetoothHidHost bluetoothHidHost() {
        return INSTANCE;
    }

    @Override
    public native boolean connect(String name, int timeoutMillis);

    @Override
    public native boolean isConnected();

    @Override
    public native int read(byte[] report, int capacity);

    @Override
    public native void disconnect();
}
