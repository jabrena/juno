package io.github.jabrena.juno.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;

/**
 * A Slamtec RPLIDAR A1 360-degree laser scanner reached through its USB adapter's CP2102 bridge, on any
 * {@link io.github.jabrena.juno.hardware.device.usb.UsbHost}. Slamtec labelled the development kit's standard module
 * A1M1-R1 in its first manuals and A1M8-R1 in later ones; both speak the same serial protocol as the A2M8, at the same
 * 115200 baud, so every command and the measurement stream are {@link RplidarA2}'s. What differs is the motor: the A1
 * has no {@code SET_MOTOR_PWM} command, and its speed follows the {@code MOTOCTL} pin. Where the adapter wires that pin
 * to the CP2102's DTR line, DTR released spins the motor and DTR asserted stops it (Slamtec's SDK calls these
 * {@code clearDTR} and {@code setDTR}); Slamtec's kit manual describes adapters that tie {@code MOTOCTL} high instead,
 * and on those the motor always turns at full speed and {@link #stopMotor()} has no effect. {@link #begin()} opens the
 * bridge with DTR released, so the head turns as soon as the adapter is open either way.
 *
 * <pre>{@code
 * UsbHost usb = new PortentaHatCarrier().getUsbHost();     // or new UsbHostShield()
 * RplidarA1 lidar = new RplidarA1(new Cp210xSerial(usb));  // once, at startup
 * int[] scan = new int[RplidarA1.DEGREES];                 // distance in mm per whole degree, 0 = no return
 * if (usb.begin() && lidar.begin() && lidar.startMotor() && lidar.startScan()) {
 *     while (true) {
 *         if (lidar.poll(scan)) {
 *             // a full revolution is in scan
 *         }
 *     }
 * }
 * }</pre>
 *
 * <p>The A1 turns at about 5.5 revolutions a second and measures about 2000 times a second, so a revolution holds
 * roughly twice the A2's points per degree of turn but arrives half as often. Allocation: the constructor allocates the
 * protocol driver it delegates to; every other call is allocation-free.
 *
 * @see <a href="https://bucket-download.slamtec.com/6494fd238cf5e0d881f56d914c6d1f355c0f582a/LR001_SLAMTEC_rplidar_protocol_v2.4_en.pdf">
 *     RPLIDAR interface protocol</a>
 * @since 0.3.0
 */
public final class RplidarA1 {
    /** The A1's UART speed: the same as the A2M8's. */
    public static final int BAUD_RATE = RplidarA2.BAUD_RATE;
    /** Entries of a scan array: one per whole degree, clockwise seen from above, 0 at the lidar's front. */
    public static final int DEGREES = RplidarA2.DEGREES;
    /** Entries {@link #info(int[])} fills: model, firmware major, firmware minor, hardware revision. */
    public static final int INFO_LENGTH = RplidarA2.INFO_LENGTH;
    /** The model series {@link #series(int)} gives an A1: the high nibble of its {@code GET_INFO} model byte. */
    public static final int SERIES_A1 = 1;
    /** The model series {@link #series(int)} gives an A2. */
    public static final int SERIES_A2 = 2;

    private final Cp210xSerial serial;
    private final RplidarA2 protocol;

    /** A lidar behind {@code serial}, the adapter's bridge; nothing is sent until {@link #begin()}. */
    public RplidarA1(Cp210xSerial serial) {
        this.serial = serial;
        this.protocol = new RplidarA2(serial);
    }

    /**
     * The RPLIDAR series a {@link #info(int[])} model byte names: {@link #SERIES_A1}, {@link #SERIES_A2}, 3 for an A3.
     */
    public static int series(int model) {
        return model >> 4;
    }

    /**
     * Opens the adapter's bridge at {@link #BAUD_RATE}, DTR released (so the motor starts turning), and stops any scan
     * still running. Returns {@code false} when the adapter is not attached or is not a CP210x.
     */
    public boolean begin() {
        return protocol.begin();
    }

    /** Spins the motor up by releasing DTR. Allow a second or two before scanning. */
    public boolean startMotor() {
        return serial.setDtr(false);
    }

    /**
     * Stops the motor by asserting DTR, on an adapter that wires {@code MOTOCTL} to DTR; one that ties it high keeps
     * the motor turning.
     */
    public boolean stopMotor() {
        return serial.setDtr(true);
    }

    /** Stops scanning and drops what is still in flight. The motor keeps its state. */
    public void stop() {
        protocol.stop();
    }

    /** Reboots the lidar's core, which clears a protection stop; takes about a second. */
    public void reset() {
        protocol.reset();
    }

    /** The lidar's health, as {@link RplidarA2#health()} reports it. */
    public int health() {
        return protocol.health();
    }

    /**
     * Fills {@code info} with the model, firmware major and minor version, and hardware revision. Returns
     * {@code false} when the lidar did not answer.
     */
    public boolean info(int[] info) {
        return protocol.info(info);
    }

    /** Starts the measurement stream. Returns {@code false} when the lidar does not acknowledge it. */
    public boolean startScan() {
        return protocol.startScan();
    }

    /**
     * Starts the measurement stream with {@code FORCE_SCAN}, which the lidar honours even when its motor speed is not
     * yet stable, as RoboPeak's Arduino driver offers; the fallback when {@link #startScan()} is not acknowledged.
     */
    public boolean startForceScan() {
        return protocol.startForceScan();
    }

    /**
     * Reads what the lidar sent since the last call. When a revolution completes, copies it into {@code scan} (360
     * distances in millimetres, 0 where no return came back) and returns {@code true}.
     */
    public boolean poll(int[] scan) {
        return protocol.poll(scan);
    }

    /** Whether the adapter is still open: {@code false} once it was unplugged or stopped answering. */
    public boolean isConnected() {
        return protocol.isConnected();
    }

    /** Complete revolutions {@link #poll(int[])} has returned since the last {@link #startScan()}. */
    public int revolutions() {
        return protocol.revolutions();
    }

    /** Measurement nodes received since the last {@link #startScan()}, valid or not. */
    public int nodes() {
        return protocol.nodes();
    }
}
