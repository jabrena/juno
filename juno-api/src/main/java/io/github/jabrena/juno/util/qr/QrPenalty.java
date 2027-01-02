package io.github.jabrena.juno.util.qr;

/**
 * The ISO/IEC 18004 mask penalty: long runs of one color, 2x2 blocks, finder-like patterns and an unbalanced share of
 * dark modules each cost points, and the encoder keeps the mask that costs least.
 *
 * @since 0.3.0
 */
final class QrPenalty {
    private static final int N1 = 3;
    private static final int N2 = 3;
    private static final int N3 = 40;
    private static final int N4 = 10;

    private final int[] runHistory = new int[7];
    private int size;

    /** Scores the masked symbol of side {@code size} in {@code matrix}. */
    int score(QrMatrix matrix, int size) {
        this.size = size;
        int result = 0;
        for (int i = 0; i < size; i++) {
            result = result + line(matrix, i, true) + line(matrix, i, false);
        }
        int dark = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean color = matrix.isDark(x, y);
                if (color) {
                    dark = dark + 1;
                }
                if (x + 1 < size && y + 1 < size && color == matrix.isDark(x + 1, y)
                        && color == matrix.isDark(x, y + 1) && color == matrix.isDark(x + 1, y + 1)) {
                    result = result + N2;
                }
            }
        }
        int total = size * size;
        int k = (abs(dark * 20 - total * 10) + total - 1) / total - 1;
        return result + k * N4;
    }

    /** Scores runs of one color and finder-like patterns along row {@code index}, or along that column. */
    private int line(QrMatrix matrix, int index, boolean row) {
        int result = 0;
        boolean runColor = false;
        int run = 0;
        for (int i = 0; i < 7; i++) {
            runHistory[i] = 0;
        }
        for (int i = 0; i < size; i++) {
            boolean color = row ? matrix.isDark(i, index) : matrix.isDark(index, i);
            if (color == runColor) {
                run = run + 1;
                if (run == 5) {
                    result = result + N1;
                } else if (run > 5) {
                    result = result + 1;
                }
            } else {
                addRun(run);
                if (!runColor) {
                    result = result + finderPatterns() * N3;
                }
                runColor = color;
                run = 1;
            }
        }
        if (runColor) {
            addRun(run);
            run = 0;
        }
        addRun(run + size);
        return result + finderPatterns() * N3;
    }

    /** Pushes a run length; the first run of a line also counts the light border before the symbol. */
    private void addRun(int length) {
        int run = runHistory[0] == 0 ? length + size : length;
        for (int i = 6; i > 0; i--) {
            runHistory[i] = runHistory[i - 1];
        }
        runHistory[0] = run;
    }

    /** Counts 1:1:3:1:1 dark-light patterns with four light modules on one side in the latest runs. */
    private int finderPatterns() {
        int n = runHistory[1];
        boolean core = n > 0 && runHistory[2] == n && runHistory[3] == n * 3 && runHistory[4] == n
                && runHistory[5] == n;
        int count = 0;
        if (core && runHistory[0] >= n * 4 && runHistory[6] >= n) {
            count = count + 1;
        }
        if (core && runHistory[6] >= n * 4 && runHistory[0] >= n) {
            count = count + 1;
        }
        return count;
    }

    static int abs(int value) {
        return value < 0 ? -value : value;
    }

    static int max(int a, int b) {
        return a > b ? a : b;
    }
}
