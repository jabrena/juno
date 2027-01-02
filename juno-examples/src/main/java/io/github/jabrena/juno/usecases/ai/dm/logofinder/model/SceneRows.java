package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

/**
 * The rows of {@link SceneImage}, indexed once so any span of any row can be decoded on its own. Read-only after
 * construction, so the subtasks that sample icons in parallel share one.
 *
 * <p>Besides each row's start, the index keeps a checkpoint every {@value #STEP} pixels: the last run that starts at
 * or before that column. An icon is about 25 pixels wide in a 1,671-pixel row, so decoding from the checkpoint before
 * it and stopping past it reads a few runs instead of the whole row.
 *
 * @since 0.3.0
 */
final class SceneRows {
    private static final int STEP = 256;
    private static final int CHECKPOINTS = (SceneImage.WIDTH + STEP - 1) / STEP;

    private final int[] offsets = new int[SceneImage.HEIGHT];
    /** Per row and checkpoint: the column where the checkpoint's run starts. */
    private final short[] checkpointX = new short[SceneImage.HEIGHT * CHECKPOINTS];
    /** Per row and checkpoint: the byte of that run, counted from the row's start. */
    private final short[] checkpointByte = new short[SceneImage.HEIGHT * CHECKPOINTS];

    SceneRows() {
        int cursor = 0;
        for (int y = 0; y < SceneImage.HEIGHT; y++) {
            offsets[y] = cursor;
            int base = y * CHECKPOINTS;
            int checkpoint = 0;
            int runX = 0;
            int runByte = 0;
            int x = 0;
            while (x < SceneImage.WIDTH) {
                while (checkpoint < CHECKPOINTS && x > checkpoint * STEP) {
                    mark(base + checkpoint, runX, runByte);
                    checkpoint++;
                }
                runX = x;
                runByte = cursor - offsets[y];
                x += SceneImage.byteAt(cursor);
                cursor++;
            }
            while (checkpoint < CHECKPOINTS) {
                mark(base + checkpoint, runX, runByte);
                checkpoint++;
            }
        }
    }

    private void mark(int index, int x, int runByte) {
        checkpointX[index] = (short) x;
        checkpointByte[index] = (short) runByte;
    }

    /** Decodes the whole of row {@code y}; see {@link #decode(int, int, int, int[], int[], int)}. */
    int decode(int y, int[] starts, int[] ends, int base) {
        return decode(y, 0, SceneImage.WIDTH - 1, starts, ends, base);
    }

    /**
     * Decodes the ink runs of row {@code y} that reach the columns {@code from..to}, inclusive, from index
     * {@code base} of {@code starts} and {@code ends}, merging the pieces of a run split at 255 pixels; returns how many
     * runs it wrote. A run that starts before the checkpoint the decoding begins at is written from that checkpoint,
     * which leaves the columns {@code from..to} exact.
     */
    int decode(int y, int from, int to, int[] starts, int[] ends, int base) {
        int index = y * CHECKPOINTS + Math.max(0, from) / STEP;
        int skipped = checkpointByte[index];
        int cursor = offsets[y] + skipped;
        int x = checkpointX[index];
        int runs = 0;
        // A row starts with background, and every byte toggles between background and ink.
        boolean ink = (skipped & 1) == 1;
        while (x < SceneImage.WIDTH && x <= to) {
            int length = SceneImage.byteAt(cursor);
            cursor++;
            if (ink && length > 0) {
                if (runs > 0 && ends[base + runs - 1] == x - 1) {
                    ends[base + runs - 1] = x + length - 1;
                } else {
                    starts[base + runs] = x;
                    ends[base + runs] = x + length - 1;
                    runs++;
                }
            }
            x += length;
            ink = !ink;
        }
        return runs;
    }
}
