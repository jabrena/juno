package io.github.jabrena.juno.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.util.Delay;

/**
 * The request and response side of the RPLIDAR protocol over a {@link Cp210xSerial}, for {@link RplidarS2}: sends
 * commands with and without a payload, waits for a response descriptor {@code A5 5A len len len len type}, and reads a
 * response's payload or a {@code GET_LIDAR_CONF} entry.
 *
 * <p>Allocation: the constructor allocates the command and response buffers; every call is allocation-free.
 *
 * @since 0.3.0
 */
final class RplidarLink {
    /** Result of a query the lidar did not answer. */
    static final int NO_ANSWER = -1;
    /** Bytes of a response payload {@link #readResponse(int)} keeps. */
    static final int RESPONSE_LENGTH = 32;

    private static final int SYNC = 0xA5;
    private static final int SYNC_RESPONSE = 0x5A;
    private static final int COMMAND_STOP = 0x25;
    private static final int COMMAND_GET_LIDAR_CONF = 0x84;
    private static final int TYPE_LIDAR_CONF = 0x20;
    private static final int RESPONSE_MILLIS = 500;
    private static final int SETTLE_MILLIS = 20;

    private final Cp210xSerial serial;
    private final byte[] command = new byte[12];
    private final int[] response = new int[RESPONSE_LENGTH];
    /** Bytes of the last response's payload, as its descriptor gave it, at most {@link #RESPONSE_LENGTH} once read. */
    private int responseLength;
    /** Milliseconds the response being read has waited for bytes so far. */
    private int waitedMillis;

    RplidarLink(Cp210xSerial serial) {
        this.serial = serial;
    }

    /** Opens the bridge at {@code baudRate} and stops any scan still running. */
    boolean begin(int baudRate) {
        if (!serial.begin(baudRate)) {
            return false;
        }
        sendAndSettle(COMMAND_STOP, SETTLE_MILLIS);
        return true;
    }

    /** Sends a command without payload, waits {@code millis}, then drops whatever arrived meanwhile. */
    void sendAndSettle(int request, int millis) {
        send(request);
        Delay.millis(millis);
        serial.flush();
    }

    /** Sends a command without payload. */
    void send(int request) {
        command[0] = (byte) SYNC;
        command[1] = (byte) request;
        serial.write(command, 0, 2);
    }

    /** Sends a command with the first {@code length} bytes of {@code payload}, at most 8, and its checksum. */
    void send(int request, byte[] payload, int length) {
        command[0] = (byte) SYNC;
        command[1] = (byte) request;
        command[2] = (byte) length;
        int checksum = SYNC ^ request ^ length;
        for (int i = 0; i < length; i++) {
            command[3 + i] = payload[i];
            checksum = checksum ^ (payload[i] & 0xFF);
        }
        command[3 + length] = (byte) checksum;
        serial.write(command, 0, 4 + length);
    }

    /**
     * Reads the configuration entry {@code key} (for scan mode {@code mode}, or none when negative) as a little-endian
     * value of {@code size} bytes, or {@link #NO_ANSWER}.
     */
    int configuration(int key, int mode, int size, byte[] scratch) {
        scratch[0] = (byte) key;
        scratch[1] = 0;
        scratch[2] = 0;
        scratch[3] = 0;
        scratch[4] = (byte) mode;
        scratch[5] = (byte) (mode >> 8);
        send(COMMAND_GET_LIDAR_CONF, scratch, mode < 0 ? 4 : 6);
        if (!readResponse(TYPE_LIDAR_CONF) || responseLength < 4 + size || response[0] != key) {
            return NO_ANSWER;
        }
        int value = 0;
        for (int i = size - 1; i >= 0; i--) {
            value = (value << 8) | response[4 + i];
        }
        return value;
    }

    /** Byte {@code index} of the last response's payload. */
    int response(int index) {
        return response[index];
    }

    /** The length of the last response's payload. */
    int responseLength() {
        return responseLength;
    }

    /**
     * Waits for a response descriptor of the given type, then reads its payload (at most {@link #RESPONSE_LENGTH}
     * bytes). Returns {@code false} on a time-out or another type.
     */
    boolean readResponse(int type) {
        if (readDescriptor() != type) {
            return false;
        }
        int length = responseLength < RESPONSE_LENGTH ? responseLength : RESPONSE_LENGTH;
        for (int i = 0; i < length; i++) {
            int value = readWithinTimeout();
            if (value < 0) {
                return false;
            }
            response[i] = value;
        }
        responseLength = length;
        return true;
    }

    /**
     * Waits for a response descriptor, keeps its payload length, and returns its type, or {@link #NO_ANSWER} on a
     * time-out.
     */
    int readDescriptor() {
        waitedMillis = 0;
        int previous = -1;
        int value = readWithinTimeout();
        while (value >= 0 && !(previous == SYNC && value == SYNC_RESPONSE)) {
            previous = value;
            value = readWithinTimeout();
        }
        if (value < 0) {
            return NO_ANSWER;
        }
        int length = 0;
        for (int i = 0; i < 4; i++) {
            value = readWithinTimeout();
            if (value < 0) {
                return NO_ANSWER;
            }
            length = length | (value << (8 * i));
        }
        responseLength = length & 0x3FFFFFFF;
        return readWithinTimeout();
    }

    /** The next byte, or -1 once the response has taken {@link #RESPONSE_MILLIS} in all. */
    private int readWithinTimeout() {
        while (true) {
            int value = serial.read();
            if (value >= 0) {
                return value;
            }
            if (waitedMillis >= RESPONSE_MILLIS) {
                return -1;
            }
            Delay.millis(1);
            waitedMillis++;
        }
    }
}
