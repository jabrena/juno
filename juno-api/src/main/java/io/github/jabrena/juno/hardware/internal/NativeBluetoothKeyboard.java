package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;

/**
 * The board's {@link BluetoothKeyboard}: each method is an intrinsic the compiler lowers to a HID-over-GATT keyboard
 * built on the ESP32 core's BLE library, so it has no Java body and cannot run, or be mocked, on a desktop JVM. Mock
 * {@link BluetoothKeyboard} instead.
 *
 * @since 0.3.0
 */
public final class NativeBluetoothKeyboard implements BluetoothKeyboard {
    /** The board's Bluetooth keyboard: the only instance. */
    public static final NativeBluetoothKeyboard INSTANCE;

    /**
     * What {@link io.github.jabrena.juno.hardware.MCU#getBluetoothKeyboard()} returns: the board's keyboard, unless a
     * whole-program emulator in a test replaced it.
     */
    private static BluetoothKeyboard keyboard;

    static {
        INSTANCE = new NativeBluetoothKeyboard();
        keyboard = INSTANCE;
    }

    private NativeBluetoothKeyboard() {
    }

    /**
     * The keyboard {@link io.github.jabrena.juno.hardware.MCU#getBluetoothKeyboard()} hands out.
     *
     * @return the board's keyboard, or the replacement a test installed
     */
    public static BluetoothKeyboard bluetoothKeyboard() {
        return keyboard;
    }

    /**
     * Makes {@link io.github.jabrena.juno.hardware.MCU#getBluetoothKeyboard()} hand out {@code replacement}: for a
     * whole-program emulator in a test, never on the board.
     *
     * @param replacement the keyboard to hand out from now on
     */
    public static void setBluetoothKeyboard(BluetoothKeyboard replacement) {
        keyboard = replacement;
    }

    @Override
    public native void begin(String name);

    @Override
    public native boolean isConnected();

    @Override
    public native void press(int key);

    @Override
    public native void release(int key);

    @Override
    public native void releaseAll();

    @Override
    public native void write(int key);

    @Override
    public native void unpair();
}
