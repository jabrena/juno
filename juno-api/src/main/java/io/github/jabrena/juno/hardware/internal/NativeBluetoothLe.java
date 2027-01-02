package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.net.BluetoothLe;

/**
 * The board's {@link BluetoothLe}: the only instance, shared by {@code MCU.getBluetoothLe()}. Each
 * method is a BLE intrinsic the compiler lowers to the core's BLE central, so it has no Java body and cannot run, or be
 * mocked, on a desktop JVM. Mock {@link BluetoothLe} instead.
 *
 * @since 0.1.0
 */
public final class NativeBluetoothLe implements BluetoothLe {
    /** The board's Bluetooth LE radio: the only instance. */
    private static final NativeBluetoothLe INSTANCE = new NativeBluetoothLe();

    private NativeBluetoothLe() {
    }

    /** The radio {@code MCU} hands out. */
    public static BluetoothLe bluetoothLe() {
        return INSTANCE;
    }

    @Override
    public native int connect(String serviceUuid, String characteristicUuid, int timeoutMillis, byte[] advertisement,
            int capacity);

    @Override
    public native boolean isConnected();

    @Override
    public native void write(byte[] message, int length);

    @Override
    public native int read(byte[] buffer, int capacity);

    @Override
    public native void disconnect();

    @Override
    public native int scan(int durationMillis);

    @Override
    public int scannedAddress(int index, byte[] address) {
        return scannedAddress(index, address, address.length);
    }

    /** Copies at most {@code capacity} bytes of the scanned device's address: the native side cannot see the length. */
    private static native int scannedAddress(int index, byte[] address, int capacity);

    @Override
    public int scannedName(int index, byte[] name) {
        return scannedName(index, name, name.length);
    }

    /** Copies at most {@code capacity} bytes of the scanned device's name: the native side cannot see the length. */
    private static native int scannedName(int index, byte[] name, int capacity);

    @Override
    public native int scannedRssi(int index);

    @Override
    public int scannedManufacturerData(int index, byte[] data) {
        return scannedManufacturerData(index, data, data.length);
    }

    /** Copies at most {@code capacity} bytes of the scanned device's manufacturer data: the native side cannot see it. */
    private static native int scannedManufacturerData(int index, byte[] data, int capacity);

    @Override
    public native boolean advertise(byte[] manufacturerData, int length);

    @Override
    public native void stopAdvertising();
}
