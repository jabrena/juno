package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

/**
 * Samples icons into their {@value IconExtractor#GRID}x{@value IconExtractor#GRID} grids, 3x3 samples per cell, with
 * the host's arithmetic, so the board's features equal the ones the model was trained on. Its buffers are its own,
 * so each subtask that samples a slice of the icons uses its own sampler.
 *
 * @since 0.3.0
 */
final class IconSampler {
    static final int CENTER_BYTES = 4;
    static final int PACKED_BYTES = (IconExtractor.GRID * IconExtractor.GRID + 7) / 8;
    static final int RECORD_BYTES = CENTER_BYTES + PACKED_BYTES;
    private static final int GRID = IconExtractor.GRID;
    private static final int SAMPLES = 3;
    private static final int MIN_INK = 3;

    private final SceneRows rows;
    private final int[] starts = new int[SceneImage.MAX_ROW_RUNS];
    private final int[] ends = new int[SceneImage.MAX_ROW_RUNS];
    private final int[] offsets = new int[GRID * SAMPLES];
    private final int[] ink = new int[GRID];

    IconSampler(SceneRows rows) {
        this.rows = rows;
    }

    /** Writes the center and the packed grid of the icon in the box {@code left..right, top..bottom} at {@code record}. */
    void sample(int left, int top, int right, int bottom, byte[] catalog, int record) {
        int centerX = (left + right) / 2;
        int centerY = (top + bottom) / 2;
        IconExtractor.putU16(catalog, record, centerX);
        IconExtractor.putU16(catalog, record + 2, centerY);
        int side = Math.max(right - left + 1, bottom - top + 1);
        int originX = centerX - side / 2;
        int originY = centerY - side / 2;
        for (int sample = 0; sample < GRID * SAMPLES; sample++) {
            int cell = sample / SAMPLES;
            int sub = sample % SAMPLES;
            // The host's own expression, so the doubles round the same way and the grid matches bit for bit.
            offsets[sample] = (int) ((cell + (sub + 0.5) / SAMPLES) * side / GRID);
        }
        int bits = record + CENTER_BYTES;
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                ink[column] = 0;
            }
            for (int sub = 0; sub < SAMPLES; sub++) {
                countInk(originX, originY + offsets[row * SAMPLES + sub]);
            }
            for (int column = 0; column < GRID; column++) {
                if (ink[column] >= MIN_INK) {
                    int index = row * GRID + column;
                    catalog[bits + (index >> 3)] |= (byte) (0x80 >>> (index & 7));
                }
            }
        }
    }

    /**
     * Adds to {@link #ink} the samples of scene row {@code y} that fall on ink, decoding only the span of the row the
     * icon covers and walking its runs once.
     */
    private void countInk(int originX, int y) {
        if (y < 0 || y >= SceneImage.HEIGHT) {
            return;
        }
        int runs = rows.decode(y, originX, originX + offsets[GRID * SAMPLES - 1], starts, ends, 0);
        int run = 0;
        for (int sample = 0; sample < GRID * SAMPLES; sample++) {
            int x = originX + offsets[sample];
            while (run < runs && ends[run] < x) {
                run++;
            }
            if (run < runs && starts[run] <= x && x >= 0) {
                ink[sample / SAMPLES]++;
            }
        }
    }
}
