package io.github.jabrena.juno.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;

/**
 * A Slamtec RPLIDAR S2 (S2M1) 360-degree time-of-flight laser scanner reached through its USB adapter's CP210x bridge,
 * on any {@link io.github.jabrena.juno.hardware.device.usb.UsbHost}. The S2 speaks the RPLIDAR protocol of the A
 * series at 1,000,000 baud, and differs from {@link RplidarA2} in three ways:
 *
 * <ul>
 *   <li>its motor is its own: it spins up when a scan starts and stops with {@link #stop()}, so there is no motor
 *       command;</li>
 *   <li>it measures 32,000 times a second, more than the legacy five-byte node stream can carry, so its usual scan
 *       mode, which the lidar names itself ({@link #typicalScanMode()}), is DenseBoost: 84-byte capsules of 40
 *       distances each ({@link #ANSWER_DENSE_CAPSULE});</li>
 *   <li>its range reaches 30 metres.</li>
 * </ul>
 *
 * <p>{@link #startScan()} asks the lidar for its typical mode and that mode's answer type, then decodes either the
 * dense capsules or, for the standard mode, legacy nodes ({@link #ANSWER_MEASUREMENT}).
 *
 * <pre>{@code
 * UsbHost usb = new PortentaHatCarrier().getUsbHost();
 * RplidarS2 lidar = new RplidarS2(new Cp210xSerial(usb));  // once, at startup
 * int[] scan = new int[RplidarS2.DEGREES];                 // distance in mm per whole degree, 0 = no return
 * if (usb.begin() && lidar.begin() && lidar.startScan()) {
 *     while (true) {
 *         if (lidar.poll(scan)) {
 *             // a full revolution is in scan
 *         }
 *     }
 * }
 * }</pre>
 *
 * <p>Allocation: the constructor allocates the 360-entry working scan, a capsule buffer and two small ones;
 * {@link #poll(int[])} and every other call are allocation-free. Call {@link #poll(int[])} continuously while scanning:
 * DenseBoost streams about 67 KB a second.
 *
 * @see <a href="https://bucket-download.slamtec.com/6494fd238cf5e0d881f56d914c6d1f355c0f582a/LR001_SLAMTEC_rplidar_protocol_v2.4_en.pdf">
 *     RPLIDAR interface protocol</a>
 * @since 0.3.0
 */
public final class RplidarS2 {
    /** The S2's UART speed. */
    public static final int BAUD_RATE = 1_000_000;
    /** Entries of a scan array: one per whole degree, clockwise seen from above, 0 at the lidar's front. */
    public static final int DEGREES = 360;
    /** Entries {@link #info(int[])} fills: model, firmware major, firmware minor, hardware revision. */
    public static final int INFO_LENGTH = 4;
    /** {@link #health()} result: the lidar works. */
    public static final int HEALTH_GOOD = 0;
    /** {@link #health()} result: the lidar works but reports a warning. */
    public static final int HEALTH_WARNING = 1;
    /** {@link #health()} result: the lidar is in protection stop; {@link #reset()} it before scanning. */
    public static final int HEALTH_ERROR = 2;
    /** {@link #health()} and query result: the lidar did not answer. */
    public static final int NO_ANSWER = RplidarLink.NO_ANSWER;
    /** The scan mode that streams legacy nodes, with the {@code SCAN} command; every RPLIDAR has it. */
    public static final int STANDARD_SCAN_MODE = 0;
    /** Answer type of a scan mode that streams five-byte nodes: the standard mode. */
    public static final int ANSWER_MEASUREMENT = 0x81;
    /** Answer type of a scan mode that streams 84-byte dense capsules: the S2's DenseBoost. */
    public static final int ANSWER_DENSE_CAPSULE = 0x85;

    private static final int COMMAND_STOP = 0x25;
    private static final int COMMAND_RESET = 0x40;
    private static final int COMMAND_SCAN = 0x20;
    private static final int COMMAND_EXPRESS_SCAN = 0x82;
    private static final int COMMAND_GET_INFO = 0x50;
    private static final int COMMAND_GET_HEALTH = 0x52;
    private static final int TYPE_INFO = 0x04;
    private static final int TYPE_HEALTH = 0x06;
    private static final int CONF_SCAN_MODE_US_PER_SAMPLE = 0x71;
    private static final int CONF_SCAN_MODE_ANSWER_TYPE = 0x75;
    private static final int CONF_SCAN_MODE_TYPICAL = 0x7C;
    private static final int INFO_PAYLOAD = 20;
    private static final int HEALTH_PAYLOAD = 3;
    private static final int NODE_LENGTH = 5;
    private static final int CAPSULE_LENGTH = 84;
    private static final int CABINS = 40;
    private static final int FULL_CIRCLE_Q6 = DEGREES << 6;
    private static final int STOP_SETTLE_MILLIS = 20;
    private static final int RESET_MILLIS = 1000;
    /** Bytes {@link #poll(int[])} handles before returning, so one call never runs for long: ~30 ms of DenseBoost. */
    private static final int POLL_BUDGET = 2048;

    private final Cp210xSerial serial;
    private final RplidarLink link;
    /** The payload of the requests this driver builds. */
    private final byte[] payload = new byte[8];
    private final byte[] capsule = new byte[CAPSULE_LENGTH];
    /** The distances of the last valid capsule, decoded once the next one gives their angles. */
    private final int[] previousCabins = new int[CABINS];
    private final LidarRevolution revolution = new LidarRevolution();
    private int answerType = ANSWER_MEASUREMENT;
    private int filled;
    private int previousStartQ6;
    private boolean previousCapsule;
    private int lastDegree;
    private boolean completed;
    private int checksumErrors;

    /** A lidar behind {@code serial}, the adapter's bridge; nothing is sent until {@link #begin()}. */
    public RplidarS2(Cp210xSerial serial) {
        this.serial = serial;
        this.link = new RplidarLink(serial);
    }

    /**
     * Opens the adapter's bridge at {@link #BAUD_RATE} and stops any scan still running. Returns {@code false} when the
     * adapter is not attached or is not a CP210x.
     */
    public boolean begin() {
        filled = 0;
        return link.begin(BAUD_RATE);
    }

    /** Stops scanning, which also stops the motor, and drops what is still in flight. */
    public void stop() {
        link.sendAndSettle(COMMAND_STOP, STOP_SETTLE_MILLIS);
        filled = 0;
    }

    /** Reboots the lidar's core, which clears a protection stop; takes about a second. */
    public void reset() {
        link.sendAndSettle(COMMAND_RESET, RESET_MILLIS);
        filled = 0;
    }

    /** The lidar's health: {@link #HEALTH_GOOD}, {@link #HEALTH_WARNING}, {@link #HEALTH_ERROR} or {@link #NO_ANSWER}. */
    public int health() {
        link.send(COMMAND_GET_HEALTH);
        if (!link.readResponse(TYPE_HEALTH) || link.responseLength() < HEALTH_PAYLOAD) {
            return NO_ANSWER;
        }
        return link.response(0);
    }

    /**
     * Fills {@code info} with the model, firmware major and minor version, and hardware revision. Returns
     * {@code false} when the lidar did not answer.
     */
    public boolean info(int[] info) {
        link.send(COMMAND_GET_INFO);
        if (!link.readResponse(TYPE_INFO) || link.responseLength() < INFO_PAYLOAD) {
            return false;
        }
        info[0] = link.response(0);
        info[1] = link.response(2);
        info[2] = link.response(1);
        info[3] = link.response(3);
        return true;
    }

    /** The scan mode the lidar recommends (DenseBoost on an S2), or {@link #NO_ANSWER}. */
    public int typicalScanMode() {
        return link.configuration(CONF_SCAN_MODE_TYPICAL, -1, 2, payload);
    }

    /**
     * The answer type {@code mode} streams: {@link #ANSWER_MEASUREMENT}, {@link #ANSWER_DENSE_CAPSULE}, another type
     * this driver does not decode, or {@link #NO_ANSWER}.
     */
    public int scanModeAnswerType(int mode) {
        return link.configuration(CONF_SCAN_MODE_ANSWER_TYPE, mode, 1, payload);
    }

    /**
     * The samples per second {@code mode} measures, or {@link #NO_ANSWER}. The lidar reports the time between samples
     * in 1/256 microsecond.
     */
    public int scanModeSampleRate(int mode) {
        int microsQ8 = link.configuration(CONF_SCAN_MODE_US_PER_SAMPLE, mode, 4, payload);
        if (microsQ8 <= 0) {
            return NO_ANSWER;
        }
        return (int) (256_000_000L / microsQ8);
    }

    /**
     * Starts the lidar's typical scan mode, falling back to the standard mode when the lidar does not name one or names
     * one whose answers this driver cannot decode. Returns {@code false} when the lidar does not acknowledge the scan.
     */
    public boolean startScan() {
        int mode = typicalScanMode();
        if (mode > STANDARD_SCAN_MODE && scanModeAnswerType(mode) == ANSWER_DENSE_CAPSULE) {
            return startScan(mode);
        }
        return startScan(STANDARD_SCAN_MODE);
    }

    /**
     * Starts scan mode {@code mode}: {@link #STANDARD_SCAN_MODE} with the {@code SCAN} command, any other with
     * {@code EXPRESS_SCAN}. Returns {@code false} when the lidar does not acknowledge it, or acknowledges it with an
     * answer type this driver does not decode.
     */
    public boolean startScan(int mode) {
        stop();
        if (mode == STANDARD_SCAN_MODE) {
            link.send(COMMAND_SCAN);
        } else {
            payload[0] = (byte) mode;
            payload[1] = 0;
            payload[2] = 0;
            payload[3] = 0;
            payload[4] = 0;
            link.send(COMMAND_EXPRESS_SCAN, payload, 5);
        }
        filled = 0;
        previousCapsule = false;
        lastDegree = 0;
        completed = false;
        checksumErrors = 0;
        revolution.restart();
        int type = link.readDescriptor();
        if (type != ANSWER_MEASUREMENT && type != ANSWER_DENSE_CAPSULE) {
            return false;
        }
        answerType = type;
        return true;
    }

    /** The answer type of the running scan: {@link #ANSWER_MEASUREMENT} or {@link #ANSWER_DENSE_CAPSULE}. */
    public int answerType() {
        return answerType;
    }

    /**
     * Reads what the lidar sent since the last call. When a revolution completes, copies it into {@code scan} (360
     * distances in millimetres, the nearest return in each whole degree, 0 where none came back) and returns
     * {@code true}; otherwise leaves {@code scan} alone and returns {@code false}.
     */
    public boolean poll(int[] scan) {
        return answerType == ANSWER_DENSE_CAPSULE ? pollCapsules(scan) : pollNodes(scan);
    }

    /**
     * Whether the adapter is still open: {@code false} once it was unplugged or stopped answering, after which
     * {@link #begin()} enumerates it again.
     */
    public boolean isConnected() {
        return serial.isOpen();
    }

    /** Complete revolutions {@link #poll(int[])} has returned since the last {@link #startScan()}. */
    public int revolutions() {
        return revolution.revolutions();
    }

    /** Measurements received since the last {@link #startScan()}, with a return or not. */
    public int nodes() {
        return revolution.samples();
    }

    /** Dense capsules dropped since the last {@link #startScan()} because their checksum did not match. */
    public int checksumErrors() {
        return checksumErrors;
    }

    private boolean pollNodes(int[] scan) {
        for (int budget = 0; budget < POLL_BUDGET; budget++) {
            int value = serial.read();
            if (value < 0) {
                return false;
            }
            capsule[filled] = (byte) value;
            filled++;
            if (filled == NODE_LENGTH) {
                if (isNode()) {
                    filled = 0;
                    if (takeNode(scan)) {
                        return true;
                    }
                } else {
                    shift(NODE_LENGTH);
                }
            }
        }
        return false;
    }

    /** Stores one legacy node; returns {@code true} when its start bit closed a revolution into {@code scan}. */
    private boolean takeNode(int[] scan) {
        int first = capsule[0] & 0xFF;
        boolean finished = false;
        if ((first & 1) != 0) {
            finished = revolution.finish(scan);
        }
        int angleQ6 = ((capsule[1] & 0xFF) >> 1) | ((capsule[2] & 0xFF) << 7);
        int distance = ((capsule[3] & 0xFF) | ((capsule[4] & 0xFF) << 8)) >> 2;
        revolution.store((angleQ6 >> 6) % DEGREES, distance);
        return finished;
    }

    /** A node's start and inverse-start bits differ and its check bit is set. */
    private boolean isNode() {
        int first = capsule[0] & 0xFF;
        boolean start = (first & 1) != 0;
        boolean inverseStart = (first & 2) != 0;
        return start != inverseStart && (capsule[1] & 1) != 0;
    }

    private boolean pollCapsules(int[] scan) {
        completed = false;
        for (int budget = 0; budget < POLL_BUDGET; budget++) {
            int value = serial.read();
            if (value < 0) {
                return completed;
            }
            capsule[filled] = (byte) value;
            filled++;
            if (filled == 1 && (value >> 4) != 0xA) {
                filled = 0;
            } else if (filled == 2 && (value >> 4) != 0x5) {
                shift(2);
            } else if (filled == CAPSULE_LENGTH) {
                takeCapsule(scan);
            }
            if (completed) {
                return true;
            }
        }
        return completed;
    }

    /**
     * Checks a whole capsule; a good one gives the angles of the previous capsule's 40 distances, which go into the
     * revolution, and its own distances wait for the next. A bad one is searched again for a capsule start.
     */
    private void takeCapsule(int[] scan) {
        int received = (capsule[0] & 0x0F) | ((capsule[1] & 0x0F) << 4);
        if (received != capsuleChecksum()) {
            checksumErrors++;
            previousCapsule = false;
            shift(CAPSULE_LENGTH);
            return;
        }
        filled = 0;
        int startQ6 = ((capsule[2] & 0xFF) | ((capsule[3] & 0xFF) << 8)) & 0x7FFF;
        if (previousCapsule) {
            int spanQ6 = startQ6 - previousStartQ6;
            if (spanQ6 < 0) {
                spanQ6 = spanQ6 + FULL_CIRCLE_Q6;
            }
            int stepQ16 = (spanQ6 << 10) / CABINS;
            int angleQ16 = previousStartQ6 << 10;
            for (int cabin = 0; cabin < CABINS; cabin++) {
                int degree = (angleQ16 >> 16) % DEGREES;
                if (degree < lastDegree && lastDegree - degree > DEGREES / 2 && revolution.finish(scan)) {
                    completed = true;
                }
                lastDegree = degree;
                revolution.store(degree, previousCabins[cabin]);
                angleQ16 = angleQ16 + stepQ16;
            }
        }
        for (int cabin = 0; cabin < CABINS; cabin++) {
            int at = 4 + cabin * 2;
            previousCabins[cabin] = (capsule[at] & 0xFF) | ((capsule[at + 1] & 0xFF) << 8);
        }
        previousStartQ6 = startQ6;
        previousCapsule = true;
    }

    private int capsuleChecksum() {
        int checksum = 0;
        for (int i = 2; i < CAPSULE_LENGTH; i++) {
            checksum = checksum ^ (capsule[i] & 0xFF);
        }
        return checksum;
    }

    /** Drops the oldest byte of the {@code length} buffered, so a stream joined mid-record still finds the boundaries. */
    private void shift(int length) {
        for (int i = 1; i < length; i++) {
            capsule[i - 1] = capsule[i];
        }
        filled = length - 1;
        if (answerType == ANSWER_DENSE_CAPSULE) {
            resync();
        }
    }

    /** Drops bytes until the buffer starts like a capsule again: {@code 0xA?} then, if present, {@code 0x5?}. */
    private void resync() {
        int start = 0;
        while (start < filled && !capsuleStartsAt(start)) {
            start++;
        }
        for (int i = start; i < filled; i++) {
            capsule[i - start] = capsule[i];
        }
        filled = filled - start;
    }

    private boolean capsuleStartsAt(int at) {
        if (((capsule[at] & 0xFF) >> 4) != 0xA) {
            return false;
        }
        return at + 1 >= filled || ((capsule[at + 1] & 0xFF) >> 4) == 0x5;
    }
}
