package io.github.jabrena.juno.hardware.internal;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Where the calls on an {@link InputStream} go in a program that has a stream class of its own: to that class's methods
 * for one of its objects, and to the board's runtime for any other stream. The compiler makes each such call a call of
 * the method here with the same name; a program without a stream class of its own never links this class.
 *
 * @since 0.3.0
 */
public final class ProgramInputStreams {
    private ProgramInputStreams() {
    }

    /** {@code stream.read()}. */
    public static int read(InputStream stream) throws IOException {
        return isProgramStream(stream) ? ((ProgramInputStream) stream).read() : stream.read();
    }

    /** {@code stream.read(buffer, offset, length)}. */
    public static int read(InputStream stream, byte[] buffer, int offset, int length) throws IOException {
        return isProgramStream(stream) ? ((ProgramInputStream) stream).read(buffer, offset, length)
                : stream.read(buffer, offset, length);
    }

    /** {@code stream.available()}. */
    public static int available(InputStream stream) throws IOException {
        return isProgramStream(stream) ? ((ProgramInputStream) stream).available() : stream.available();
    }

    /** {@code stream.close()}. */
    public static void close(InputStream stream) throws IOException {
        if (isProgramStream(stream)) {
            ((ProgramInputStream) stream).close();
        } else {
            stream.close();
        }
    }

    /** The board's {@code Properties} parser reads SD card files only, so it refuses a program's own stream. */
    public static void load(Properties properties, InputStream stream) throws IOException {
        if (isProgramStream(stream)) {
            throw new UnsupportedOperationException("Properties.load reads SD card files only");
        }
        properties.load(stream);
    }

    private static boolean isProgramStream(InputStream stream) {
        return isObject(stream) && ((ProgramInputStream) stream).marker == ProgramInputStream.MARKER;
    }

    /**
     * Whether {@code stream} is an object in the board's arena, not a runtime handle such as an SD card file's. The
     * compiler lowers the call; on the JVM it answers for {@link ProgramInputStream} objects.
     */
    static boolean isObject(InputStream stream) {
        return stream instanceof ProgramInputStream;
    }
}
