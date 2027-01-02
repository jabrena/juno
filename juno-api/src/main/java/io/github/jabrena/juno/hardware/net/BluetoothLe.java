package io.github.jabrena.juno.hardware.net;

/**
 * The board's Bluetooth LE radio, as a central: it scans for a device that advertises a service, connects to it, and
 * exchanges messages with one characteristic of that service. It knows no protocol; a protocol built on it, such as
 * {@link io.github.jabrena.juno.remote.lego.poweredup.RemotePoweredUpHub}, frames its own messages.
 *
 * <p>It exists only on the boards with a BLE adapter: UNO R4 WiFi
 * ({@link io.github.jabrena.juno.hardware.MCU#getBluetoothLe()}), Portenta H7, Nano ESP32, AI Thinker ESP32-CAM,
 * M5Stack Cardputer, M5Stack Chain Captain, LILYGO T-Display-S3 and Raspberry Pi Pico 2 W. The UNO R3 has none, so
 * the compiler rejects those accessor calls. The M5Stack CoreP4X only scans, through
 * {@link io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6#getBluetoothLe()}. Get it once, at
 * startup, and pass it to the protocols built on it.
 *
 * <p>The radio holds one connection at a time. Its messages are copied through caller-owned byte arrays, so the calls
 * allocate nothing.
 *
 * <p>It can also list the devices around it: {@link #scan} listens to every advertisement for a while, and the
 * {@code scanned*} methods then read each device it heard, strongest signal first.
 *
 * @since 0.1.0
 */
public interface BluetoothLe {
    /** The most devices one {@link #scan} keeps; a device first heard after the list is full is left out. */
    int SCAN_CAPACITY = 24;

    /** The length of a {@link #scannedAddress} in bytes: six hex pairs separated by colons. */
    int ADDRESS_LENGTH = 17;

    /** The most manufacturer-data bytes a {@link #scan} keeps for each device: a whole advertisement's worth. */
    int MANUFACTURER_DATA_CAPACITY = 31;

    /**
     * The most manufacturer-data bytes {@link #advertise} sends, company identifier included: what is left of a legacy
     * advertisement's 31 bytes after the flags and the manufacturer structure's own header.
     */
    int ADVERTISEMENT_CAPACITY = 26;

    /**
     * Listens for {@code durationMillis} to every device that advertises, without connecting to any, and keeps up to
     * {@link #SCAN_CAPACITY} of them, sorted by signal strength, strongest first. Each call starts a new list.
     *
     * @return how many devices were heard, or {@code -1} when the radio could not start
     */
    int scan(int durationMillis);

    /**
     * Copies the address of the scanned device {@code index} into {@code address}, as ASCII text such as
     * {@code 90:84:2b:4e:5f:12} ({@link #ADDRESS_LENGTH} bytes), truncated to the array's length.
     *
     * @return how many bytes were copied, or 0 when {@code index} is not a scanned device
     */
    int scannedAddress(int index, byte[] address);

    /**
     * Copies the name the scanned device {@code index} advertises into {@code name}, as UTF-8 bytes, truncated to the
     * array's length.
     *
     * @return how many bytes were copied: 0 when the device advertises no name or {@code index} is not a scanned device
     */
    int scannedName(int index, byte[] name);

    /**
     * The signal strength of the scanned device {@code index}, from its latest advertisement.
     *
     * @return the RSSI in dBm (closer to 0 is stronger), or 0 when {@code index} is not a scanned device or the radio
     *     does not report it (Raspberry Pi Pico 2 W)
     */
    int scannedRssi(int index);

    /**
     * Copies the manufacturer-specific data of the scanned device {@code index} into {@code data}, truncated to the
     * array's length, from its latest advertisement that carried some. It starts with the Bluetooth SIG company
     * identifier, little-endian ({@code (data[0] & 0xFF) | (data[1] & 0xFF) << 8}: {@code 0x004C} for Apple,
     * {@code 0x0397} for LEGO), followed by the company's own bytes. It tells apart devices that advertise no name.
     *
     * @return how many bytes were copied: 0 when the device advertises none or {@code index} is not a scanned device
     */
    int scannedManufacturerData(int index, byte[] data);

    /**
     * Scans for the first device advertising {@code serviceUuid}, connects to it, and subscribes to notifications on
     * {@code characteristicUuid}. Waits at most {@code timeoutMillis}, or indefinitely when it is zero or negative.
     * Copies up to {@code capacity} bytes of the device's manufacturer data into {@code advertisement}.
     *
     * @return the manufacturer data's length, once connected; {@code -1} when no device connected in time
     */
    int connect(String serviceUuid, String characteristicUuid, int timeoutMillis, byte[] advertisement, int capacity);

    /** Whether a device connected by {@link #connect} is still connected. */
    boolean isConnected();

    /** Writes the first {@code length} bytes of {@code message} to the connected device's characteristic. */
    void write(byte[] message, int length);

    /**
     * Copies the next notification from the connected device into {@code buffer}, up to {@code capacity} bytes, and
     * returns its length. Returns {@code 0} when no notification is waiting; a notification is never empty.
     */
    int read(byte[] buffer, int capacity);

    /** Disconnects from the connected device. */
    void disconnect();

    /**
     * Broadcasts {@code manufacturerData[0..length)} as this board's BLE advertisement, without waiting for any device
     * to connect: a legacy advertisement holding the flags structure ({@code 02 01 06}) and then one
     * manufacturer-specific structure with these bytes, the company identifier first, little-endian. Nothing else is
     * added, so the data always starts at byte 15 of the advertising PDU, which a receiver that decodes the raw radio
     * frame (a Mould King module) relies on. A further call replaces the data; the board keeps advertising it, about
     * every 20 ms, until {@link #stopAdvertising}.
     *
     * <p>Only the ESP32 boards can broadcast their own data; the compiler rejects this call on the others.
     *
     * @return true once the board advertises the data; false when the radio did not start or {@code length} is not
     *     between 2 and {@link #ADVERTISEMENT_CAPACITY}
     */
    boolean advertise(byte[] manufacturerData, int length);

    /** Stops the advertisement {@link #advertise} started; does nothing when the board is not advertising. */
    void stopAdvertising();
}
