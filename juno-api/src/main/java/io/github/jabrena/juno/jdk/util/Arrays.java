package io.github.jabrena.juno.jdk.util;

/**
 * The board-side {@code java.util.Arrays} subset required by Phase 1 primitive collections.
 *
 * @since 0.3.0
 */
public final class Arrays {
    private Arrays() {
    }

    /** Fills the complete {@code array} with {@code value}. */
    public static void fill(int[] array, int value) {
        fill(array, 0, array.length, value);
    }

    /** Fills {@code array[fromIndex, toIndex)} with {@code value}. */
    public static void fill(int[] array, int fromIndex, int toIndex, int value) {
        for (int index = fromIndex; index < toIndex; index++) {
            array[index] = value;
        }
    }

    /** Sorts the complete {@code array} in ascending order. */
    public static void sort(int[] array) {
        sort(array, 0, array.length);
    }

    /** Sorts {@code array[fromIndex, toIndex)} in ascending order. */
    public static void sort(int[] array, int fromIndex, int toIndex) {
        for (int index = fromIndex + 1; index < toIndex; index++) {
            int value = array[index];
            int insertion = index - 1;
            while (insertion >= fromIndex && array[insertion] > value) {
                array[insertion + 1] = array[insertion];
                insertion--;
            }
            array[insertion + 1] = value;
        }
    }
}
