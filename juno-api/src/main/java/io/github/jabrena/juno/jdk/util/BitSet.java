package io.github.jabrena.juno.jdk.util;

/** The board-side {@code java.util.BitSet} subset required by {@code BooleanArrayList}. */
public final class BitSet {
    private int[] words = new int[0];

    public BitSet() {
    }

    public BitSet(int nbits) {
        if (nbits > 0) {
            words = new int[(nbits + 31) >>> 5];
        }
    }

    public boolean get(int bitIndex) {
        return wordIndex(bitIndex) < words.length && (word(bitIndex) & mask(bitIndex)) != 0;
    }

    public void set(int bitIndex) {
        ensureCapacity(bitIndex);
        words[wordIndex(bitIndex)] |= mask(bitIndex);
    }

    public void set(int bitIndex, boolean value) {
        if (value) {
            set(bitIndex);
        } else {
            clear(bitIndex);
        }
    }

    public void set(int fromIndex, int toIndex, boolean value) {
        for (int bitIndex = fromIndex; bitIndex < toIndex; bitIndex++) {
            set(bitIndex, value);
        }
    }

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
