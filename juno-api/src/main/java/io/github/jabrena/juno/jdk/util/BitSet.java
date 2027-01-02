package io.github.jabrena.juno.jdk.util;

/**
 * The board-side {@code java.util.BitSet} subset required by {@code BooleanArrayList}.
 *
 * @since 0.3.0
 */
public final class BitSet {
    private int[] words = new int[0];

    /** Creates an empty bit set. */
    public BitSet() {
    }

    /** Creates an empty bit set with capacity for {@code nbits} bits. */
    public BitSet(int nbits) {
        if (nbits > 0) {
            words = new int[(nbits + 31) >>> 5];
        }
    }

    /** Returns whether {@code bitIndex} is set. */
    public boolean get(int bitIndex) {
        return wordIndex(bitIndex) < words.length && (word(bitIndex) & mask(bitIndex)) != 0;
    }

    /** Sets {@code bitIndex}. */
    public void set(int bitIndex) {
        ensureCapacity(bitIndex);
        words[wordIndex(bitIndex)] |= mask(bitIndex);
    }

    /** Sets or clears {@code bitIndex} according to {@code value}. */
    public void set(int bitIndex, boolean value) {
        if (value) {
            set(bitIndex);
        } else {
            clear(bitIndex);
        }
    }

    /** Sets or clears the half-open range according to {@code value}. */
    public void set(int fromIndex, int toIndex, boolean value) {
        for (int bitIndex = fromIndex; bitIndex < toIndex; bitIndex++) {
            set(bitIndex, value);
        }
    }

    /** Clears {@code bitIndex}. */
    public void clear(int bitIndex) {
        if (wordIndex(bitIndex) < words.length) {
            words[wordIndex(bitIndex)] &= ~mask(bitIndex);
        }
    }

    private void ensureCapacity(int bitIndex) {
        int required = wordIndex(bitIndex) + 1;
        if (required > words.length) {
            int[] expanded = new int[Math.max(required, words.length * 2)];
            System.arraycopy(words, 0, expanded, 0, words.length);
            words = expanded;
        }
    }

    private int word(int bitIndex) {
        return words[wordIndex(bitIndex)];
    }

    private static int wordIndex(int bitIndex) {
        return bitIndex >>> 5;
    }

    private static int mask(int bitIndex) {
        return 1 << bitIndex;
    }
}
