package io.github.jabrena.juno.util.qr;

/**
 * The module grid of one symbol, bit-packed: the function patterns (finders, timing, alignment, format and version
 * information), the codewords placed in zig-zag column pairs, and the mask with the lowest {@link QrPenalty}.
 *
 * @since 0.3.0
 */
final class QrMatrix {
    /** The side of the largest symbol in modules. */
    static final int MAX_SIZE = 57;

    private static final int BITMAP_BYTES = (MAX_SIZE * MAX_SIZE + 7) / 8;

    private final byte[] modules = new byte[BITMAP_BYTES];
    private final byte[] function = new byte[BITMAP_BYTES];
    private final int[] alignment = new int[7];
    private final QrPenalty penalty = new QrPenalty();
    private int version;
    private int size;
    private int levelBits;

    /** Lays out {@code codewords} as a {@code version} symbol at {@code level} and applies the best mask. */
    void build(QrCodewords codewords, int version, QrErrorCorrection level) {
        this.version = version;
        this.size = 4 * version + 17;
        this.levelBits = level.formatBits();
        for (int i = 0; i < BITMAP_BYTES; i++) {
            modules[i] = 0;
            function[i] = 0;
        }
        drawFunctionPatterns();
        drawCodewords(codewords);
        applyBestMask();
    }

    /** Whether the module at column {@code x}, row {@code y} is dark; both must lie inside the symbol. */
    boolean isDark(int x, int y) {
        return bit(modules, x, y);
    }

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {
            setFunction(6, i, i % 2 == 0);
            setFunction(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int count = alignmentPositions();
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < count; j++) {
                boolean corner = (i == 0 && j == 0) || (i == 0 && j == count - 1) || (i == count - 1 && j == 0);
                if (!corner) {
                    drawAlignment(alignment[i], alignment[j]);
                }
            }
        }
        drawFormatBits(0);
        drawVersion();
    }

    private void drawFinder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int distance = QrPenalty.max(QrPenalty.abs(dx), QrPenalty.abs(dy));
                int xx = x + dx;
                int yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) {
                    setFunction(xx, yy, distance != 2 && distance != 4);
                }
            }
        }
    }

    private void drawAlignment(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFunction(x + dx, y + dy, QrPenalty.max(QrPenalty.abs(dx), QrPenalty.abs(dy)) != 1);
            }
        }
    }

    /** Fills {@link #alignment} with the alignment-pattern centers and returns how many there are. */
    private int alignmentPositions() {
        if (version == 1) {
            return 0;
        }
        int count = version / 7 + 2;
        int step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        alignment[0] = 6;
        int position = size - 7;
        for (int i = count - 1; i >= 1; i--) {
            alignment[i] = position;
            position = position - step;
        }
        return count;
    }

    private void drawFormatBits(int mask) {
        int value = levelBits << 3 | mask;
        int remainderBits = value;
        for (int i = 0; i < 10; i++) {
            remainderBits = (remainderBits << 1) ^ ((remainderBits >>> 9) * 0x537);
        }
        int bits = (value << 10 | remainderBits) ^ 0x5412;
        for (int i = 0; i <= 5; i++) {
            setFunction(8, i, bitOf(bits, i));
        }
        setFunction(8, 7, bitOf(bits, 6));
        setFunction(8, 8, bitOf(bits, 7));
        setFunction(7, 8, bitOf(bits, 8));
        for (int i = 9; i < 15; i++) {
            setFunction(14 - i, 8, bitOf(bits, i));
        }
        for (int i = 0; i < 8; i++) {
            setFunction(size - 1 - i, 8, bitOf(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            setFunction(8, size - 15 + i, bitOf(bits, i));
        }
        setFunction(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7) {
            return;
        }
        int remainderBits = version;
        for (int i = 0; i < 12; i++) {
            remainderBits = (remainderBits << 1) ^ ((remainderBits >>> 11) * 0x1F25);
        }
        int bits = version << 12 | remainderBits;
        for (int i = 0; i < 18; i++) {
            boolean dark = bitOf(bits, i);
            int a = size - 11 + i % 3;
            int b = i / 3;
            setFunction(a, b, dark);
            setFunction(b, a, dark);
        }
    }

    /** Places the interleaved codewords in the zig-zag column pairs, skipping function modules. */
    private void drawCodewords(QrCodewords codewords) {
        int index = 0;
        int limit = codewords.count() * 8;
        for (int right = size - 1; right >= 1; right = right - 2) {
            if (right == 6) {
                right = 5;
            }
            boolean upward = ((right + 1) & 2) == 0;
            for (int vertical = 0; vertical < size; vertical++) {
                int y = upward ? size - 1 - vertical : vertical;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (!bit(function, x, y) && index < limit) {
                        set(modules, x, y, codewords.bit(index));
                        index = index + 1;
                    }
                }
            }
        }
    }

    private void applyBestMask() {
        int best = 0;
        int lowest = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormatBits(mask);
            int score = penalty.score(this, size);
            if (score < lowest) {
                best = mask;
                lowest = score;
            }
            applyMask(mask);
        }
        applyMask(best);
        drawFormatBits(best);
    }

    /** XORs mask pattern {@code mask} over the non-function modules; applying it twice undoes it. */
    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!bit(function, x, y) && masked(mask, x, y)) {
                    set(modules, x, y, !bit(modules, x, y));
                }
            }
        }
    }

    private static boolean masked(int mask, int x, int y) {
        return switch (mask) {
            case 0 -> (x + y) % 2 == 0;
            case 1 -> y % 2 == 0;
            case 2 -> x % 3 == 0;
            case 3 -> (x + y) % 3 == 0;
            case 4 -> (x / 3 + y / 2) % 2 == 0;
            case 5 -> x * y % 2 + x * y % 3 == 0;
            case 6 -> (x * y % 2 + x * y % 3) % 2 == 0;
            default -> ((x + y) % 2 + x * y % 3) % 2 == 0;
        };
    }

    private void setFunction(int x, int y, boolean dark) {
        set(modules, x, y, dark);
        set(function, x, y, true);
    }

    private boolean bit(byte[] bitmap, int x, int y) {
        int index = y * size + x;
        return ((bitmap[index >>> 3] >>> (index & 7)) & 1) != 0;
    }

    private void set(byte[] bitmap, int x, int y, boolean value) {
        int index = y * size + x;
        int mask = 1 << (index & 7);
        if (value) {
            bitmap[index >>> 3] = (byte) (bitmap[index >>> 3] | mask);
        } else {
            bitmap[index >>> 3] = (byte) (bitmap[index >>> 3] & ~mask);
        }
    }

    private static boolean bitOf(int value, int index) {
        return ((value >>> index) & 1) != 0;
    }
}
