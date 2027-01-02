package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

/**
 * Turns an icon into the JDM1 feature vector the board reads: a {@code size} by {@code size} grid over the icon's square
 * box, one 0/1 feature per cell (set when a third of the cell is ink, so thin outlines survive), packed one bit each.
 *
 * @since 0.3.0
 */
public final class IconGrid {
    /** Sub-samples per cell side: a cell is ink when at least {@link #MIN_INK} of its 3x3 samples are. */
    private static final int SAMPLES = 3;
    private static final int MIN_INK = 3;
    private final int size;

    public IconGrid(int size) {
        if (size <= 0) {
            throw new IllegalArgumentException("grid size must be positive");
        }
        this.size = size;
    }

    public int size() {
        return size;
    }

    public int features() {
        return size * size;
    }

    public int packedBytes() {
        return (features() + 7) / 8;
    }

    /** The 0/1 features of {@code icon} in {@code mask}, row by row. */
    public int[] features(ForegroundMask mask, IconBox icon) {
        int[] features = new int[features()];
        int side = Math.max(icon.width(), icon.height());
        int originX = icon.centerX() - side / 2;
        int originY = icon.centerY() - side / 2;
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int ink = 0;
                for (int sy = 0; sy < SAMPLES; sy++) {
                    for (int sx = 0; sx < SAMPLES; sx++) {
                        int x = originX + (int) ((column + (sx + 0.5) / SAMPLES) * side / size);
                        int y = originY + (int) ((row + (sy + 0.5) / SAMPLES) * side / size);
                        if (mask.at(x, y)) {
                            ink++;
                        }
                    }
                }
                features[row * size + column] = ink >= MIN_INK ? 1 : 0;
            }
        }
        return features;
    }

    /** Packs 0/1 features most significant bit first, the order {@code IconCatalog} unpacks them on the board. */
    public byte[] pack(int[] features) {
        byte[] packed = new byte[packedBytes()];
        for (int index = 0; index < features.length; index++) {
            if (features[index] != 0) {
                packed[index >> 3] |= (byte) (0x80 >>> (index & 7));
            }
        }
        return packed;
    }

    public static float[] asFloats(int[] features) {
        float[] floats = new float[features.length];
        for (int index = 0; index < features.length; index++) {
            floats[index] = features[index];
        }
        return floats;
    }
}
