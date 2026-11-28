package io.github.jabrena.juno.jdk.lang;

/** The board-side {@code java.lang.Integer} bit-operation subset. */
@SuppressWarnings("AvoidCommonTypeNames")
public final class Integer {
    private Integer() {
    }

    /** Returns the highest one bit in {@code value}, or zero when it is zero. */
    public static int highestOneBit(int value) {
        value |= value >> 1;
        value |= value >> 2;
        value |= value >> 4;
        value |= value >> 8;
        value |= value >> 16;
        return value - (value >>> 1);
    }

    /** Returns the number of zero bits following the lowest-order one bit. */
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

    /** Returns the number of one bits in {@code value}. */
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
