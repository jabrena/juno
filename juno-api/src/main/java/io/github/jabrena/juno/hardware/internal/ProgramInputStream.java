package io.github.jabrena.juno.hardware.internal;

import java.io.IOException;
import java.io.InputStream;

/**
 * The superclass the compiler gives a program's own {@link InputStream} classes on the board, where every other stream
 * is a runtime handle without Java methods. It holds {@link InputStream}'s default bodies, so a class that only
 * implements {@link #read()} behaves as it does on the JVM. A program never names it.
 *
 * @since 0.3.0
 */
public abstract class ProgramInputStream extends InputStream {
    static final int MARKER = 0x4A505354;

    /**
     * Set by the constructor, so an object of a board-side stream class is never taken for a program's own. A field, not
     * a method: a virtual call would already need the answer.
     */
    int marker;

    /** Marks the object as one of the program's own streams. */
    protected ProgramInputStream() {
        marker = MARKER;
    }

    @Override
    public int read(byte[] buffer) throws IOException {
        return read(buffer, 0, buffer.length);
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        // Objects.checkFromIndexSize, which has no board-side counterpart.
        if (offset < 0 || length < 0 || length > buffer.length - offset) {
            throw new IndexOutOfBoundsException("range outside the buffer");
        }
        if (length == 0) {
            return 0;
        }
        int value = read();
        if (value == -1) {
            return -1;
        }
        buffer[offset] = (byte) value;
        int count = 1;
        while (count < length) {
            try {
                value = read();
            } catch (IOException e) {
                // As on the JVM: the bytes already read are returned, and the next read reports the failure.
                return count;
            }
            if (value == -1) {
                return count;
            }
            buffer[offset + count] = (byte) value;
            count++;
        }
        return count;
    }

    @Override
    public int available() throws IOException {
        return 0;
    }

    @Override
    public void close() throws IOException {
    }
}
