package io.github.jabrena.juno.hardware.hid;

/**
 * The board as the host of a Bluetooth LE input device (HID over GATT), such as a joystick or a mouse: it pairs with
 * the device, as a phone would, and reads the reports it sends when it is moved or pressed. What a report's bytes mean
 * depends on the device, so a driver such as
 * {@link io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick} decodes them.
 *
 * <p>It exists on the UNO Q, from {@link io.github.jabrena.juno.hardware.MCU#getBluetoothHidHost()}, and on the
 * M5Stack CoreP4X, from
 * {@link io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6#getBluetoothHidHost()}. The UNO Q has one radio
 * for it and {@code BluetoothLe}, so a program there uses one of the two. A unit test passes
 * {@code mock(BluetoothHidHost.class)} instead. It holds one device at a time, and its calls allocate nothing.
 *
 * @since 0.3.0
 */
public interface BluetoothHidHost {
    /** The most bytes {@link #read} copies: the report identifier and the report itself. */
    int REPORT_CAPACITY = 21;

    /**
     * Waits for a device that advertises exactly {@code name}, connects to it, pairs, and starts receiving its reports.
     * A device already connected to a phone or a computer does not advertise, so disconnect it there first. Waits at
     * most about {@code timeoutMillis}, or indefinitely when it is zero or negative.
     *
     * @return whether the device is connected
     */
    boolean connect(String name, int timeoutMillis);

    /** Whether the device is still connected; one that switches itself off to save power is not. */
    boolean isConnected();

    /**
     * Copies the oldest report not read yet into {@code report}: its identifier in {@code report[0]}, then its bytes,
     * up to {@code capacity} in all. Reports wait in a queue of 32, so a short press is not lost between two calls; a
     * report that arrives while the queue is full is dropped.
     *
     * @return how many bytes were copied, or 0 when no report is waiting
     */
    int read(byte[] report, int capacity);

    /** Disconnects from the device. */
    void disconnect();
}
