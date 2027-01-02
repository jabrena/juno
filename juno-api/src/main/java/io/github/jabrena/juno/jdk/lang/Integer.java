package io.github.jabrena.juno.jdk.lang;

/**
 * Board-side subset of {@code java.lang.Integer}: the box javac creates for an {@code int} stored as a reference, such as
 * an element of a {@code BlockingQueue<Integer>}, and the bit operations primitive collections use.
 *
 * <p>Every {@code valueOf} allocates. Unlike the JDK there is no cache of small values, which would cost the arena
 * 256 objects, so compare boxes by their {@code int} values, never with {@code ==}.
 *
 * @since 0.3.0
 */
@SuppressWarnings("AvoidCommonTypeNames")
public final class Integer {
    private final int value;

    private Integer(int value) {
        this.value = value;
    }

    /** Returns a box holding {@code value}. */
    public static Integer valueOf(int value) {
        return new Integer(value);
    }

    /** Returns the value this box holds. */
    public int intValue() {
        return value;
    }

    /** Returns the highest one-bit mask at or below {@code value}. */
    public static int highestOneBit(int value) {
        value |= value >> 1;
        value |= value >> 2;
        value |= value >> 4;
        value |= value >> 8;
        value |= value >> 16;
        return value - (value >>> 1);
    }

    /** Returns the number of zero bits preceding the lowest one-bit in {@code value}. */
    public static int numberOfTrailingZeros(int value) {
        if (value == 0) {
            return 32;
        }
        int count = 0;
        while ((value & 1) == 0) {
            value >>>= 1;
            count++;
        }
        return count;
    }

    /** Returns the number of one-bits in {@code value}. */
    public static int bitCount(int value) {
        value -= (value >>> 1) & 0x55555555;
        value = (value & 0x33333333) + ((value >>> 2) & 0x33333333);
        return (((value + (value >>> 4)) & 0x0F0F0F0F) * 0x01010101) >>> 24;
    }

    /** Returns {@code value} with its bit order reversed. */
    public static int reverse(int value) {
        value = ((value >>> 1) & 0x55555555) | ((value & 0x55555555) << 1);
        value = ((value >>> 2) & 0x33333333) | ((value & 0x33333333) << 2);
        value = ((value >>> 4) & 0x0F0F0F0F) | ((value & 0x0F0F0F0F) << 4);
        return (value >>> 16) | (value << 16);
    }
}
