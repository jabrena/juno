package io.github.jabrena.juno.hardware.serial;

/**
 * USB serial output recognized as compiler intrinsics by Juno.
 *
 * @since 0.1.0
 */
public final class Serial {
    private Serial() {
    }

    /**
     * Starts serial communication at a standard Arduino CLI monitor rate.
     *
     * @param baudRate the data rate to use
     */
    public static void begin(BaudRate baudRate) {
        begin(baudRate.bitsPerSecond());
    }

    /**
     * Starts serial communication at a custom data rate. Prefer {@link #begin(BaudRate)} when the
     * rate is represented by {@link BaudRate}.
     *
     * @param baudRate the data rate in bits per second
     */
    public static native void begin(int baudRate);

    /**
     * Returns how many bytes the host has sent and the program has not read yet, from {@code 0} up.
     *
     * @return the number of unread bytes waiting in the receive buffer
     */
    public static native int available();

    /**
     * Reads the next byte the host sent, {@code 0..255}, or {@code -1} when none is waiting. Call {@link #available()}
     * first, or treat {@code -1} as "nothing yet".
     *
     * @return the next received byte, or {@code -1}
     */
    public static native int read();

    /**
     * Writes one byte as is, such as a character {@code 'A'}, without converting it to its decimal digits the way
     * {@link #print(int)} does.
     *
     * @param value the byte to send; only its low eight bits are written
     */
    public static native void write(int value);

    /**
     * Prints a boolean as {@code true} or {@code false} without a trailing line ending.
     *
     * @param value the boolean to print
     */
    public static void print(boolean value) {
        if (value) {
            print("true");
        } else {
            print("false");
        }
    }

    /**
     * Prints a boolean as {@code true} or {@code false} followed by a line ending.
     *
     * @param value the boolean to print
     */
    public static void println(boolean value) {
        if (value) {
            println("true");
        } else {
            println("false");
        }
    }

    /**
     * Prints a character, such as {@code '.'}, without a trailing line ending: the character itself, encoded as UTF-8,
     * the way {@code System.out.print(char)} does, not its numeric code the way {@link #print(int)} would.
     *
     * @param value the character to print
     */
    public static void print(char value) {
        if (value < 0x80) {
            write(value);
        } else if (value < 0x800) {
            write(0xC0 | (value >> 6));
            write(0x80 | (value & 0x3F));
        } else {
            write(0xE0 | (value >> 12));
            write(0x80 | ((value >> 6) & 0x3F));
            write(0x80 | (value & 0x3F));
        }
    }

    /**
     * Prints a character, encoded as UTF-8, followed by a line ending.
     *
     * @param value the character to print
     */
    public static void println(char value) {
        print(value);
        println("");
    }

    /**
     * Prints an integer without a trailing line ending.
     *
     * @param value the integer to print
     */
    public static native void print(int value);

    /**
     * Prints an integer followed by a line ending.
     *
     * @param value the integer to print
     */
    public static native void println(int value);

    /**
     * Prints a 64-bit integer without a trailing line ending.
     *
     * @param value the integer to print
     */
    public static native void print(long value);

    /**
     * Prints a 64-bit integer followed by a line ending.
     *
     * @param value the integer to print
     */
    public static native void println(long value);

    /**
     * Prints a single-precision floating-point value without a trailing line ending.
     *
     * @param value the value to print
     */
    public static native void print(float value);

    /**
     * Prints a single-precision floating-point value followed by a line ending.
     *
     * @param value the value to print
     */
    public static native void println(float value);

    /**
     * Prints a double-precision floating-point value without a trailing line ending.
     *
     * @param value the value to print
     */
    public static native void print(double value);

    /**
     * Prints a double-precision floating-point value followed by a line ending.
     *
     * @param value the value to print
     */
    public static native void println(double value);

    /**
     * Prints a compile-time string literal without a trailing line ending. Juno has no heap for a
     * runtime string value.
     *
     * @param message the compile-time string literal to print
     */
    public static native void print(String message);

    /**
     * Prints a compile-time string literal followed by a line ending. Juno has no heap for a runtime
     * string value.
     *
     * @param message the compile-time string literal to print
     */
    public static native void println(String message);
}
