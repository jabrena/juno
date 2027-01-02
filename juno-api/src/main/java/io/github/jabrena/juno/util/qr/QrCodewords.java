package io.github.jabrena.juno.util.qr;

/**
 * The codeword sequence of one symbol: the byte-mode bit stream padded to the version's data capacity, split into
 * blocks, each followed by its Reed-Solomon error-correction codewords, and interleaved in placement order.
 *
 * @since 0.3.0
 */
final class QrCodewords {
    /** The most codewords one symbol carries: version 10. */
    static final int MAX_CODEWORDS = 346;

    private static final int MAX_ECC_PER_BLOCK = 30;
    private static final int MODE_BYTE = 0x4;

    /** Error-correction codewords per block, indexed by {@code level * 11 + version}. */
    private static final byte[] ECC_CODEWORDS_PER_BLOCK = {
        0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18,
        0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26,
        0, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24,
        0, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28,
    };

    /** Error-correction blocks, indexed by {@code level * 11 + version}. */
    private static final byte[] ERROR_CORRECTION_BLOCKS = {
        0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4,
        0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5,
        0, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8,
        0, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8,
    };

    private final byte[] data = new byte[MAX_CODEWORDS];
    private final byte[] codewords = new byte[MAX_CODEWORDS];
    private final byte[] divisor = new byte[MAX_ECC_PER_BLOCK];
    private final byte[] remainder = new byte[MAX_ECC_PER_BLOCK];
    private int dataBits;
    private int total;

    /** Whether {@code length} payload bytes fit {@code version} at {@code level} in byte mode. */
    static boolean fits(int version, QrErrorCorrection level, int length) {
        return 4 + (version < 10 ? 8 : 16) + length * 8 <= dataCodewords(version, level) * 8;
    }

    /** Data and error-correction modules of {@code version}: every module outside the function patterns. */
    static int rawDataModules(int version) {
        int result = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int alignments = version / 7 + 2;
            result = result - ((25 * alignments - 10) * alignments - 55);
            if (version >= 7) {
                result = result - 36;
            }
        }
        return result;
    }

    private static int dataCodewords(int version, QrErrorCorrection level) {
        int row = level.tableIndex() * 11 + version;
        return rawDataModules(version) / 8 - ECC_CODEWORDS_PER_BLOCK[row] * ERROR_CORRECTION_BLOCKS[row];
    }

    /** Builds the interleaved codewords for {@code bytes[0..length)}, which must {@link #fits} the version. */
    void build(byte[] bytes, int length, int version, QrErrorCorrection level) {
        total = rawDataModules(version) / 8;
        writeData(bytes, length, version, dataCodewords(version, level));
        writeErrorCorrection(level.tableIndex() * 11 + version);
    }

    /** How many codewords {@link #build} produced. */
    int count() {
        return total;
    }

    /** Bit {@code index} of the interleaved sequence, most significant bit of each codeword first. */
    boolean bit(int index) {
        return ((codewords[index >>> 3] >>> (7 - (index & 7))) & 1) != 0;
    }

    private void writeData(byte[] bytes, int length, int version, int capacity) {
        for (int i = 0; i < capacity; i++) {
            data[i] = 0;
        }
        dataBits = 0;
        appendBits(MODE_BYTE, 4);
        appendBits(length, version < 10 ? 8 : 16);
        for (int i = 0; i < length; i++) {
            appendBits(bytes[i] & 0xFF, 8);
        }
        int terminator = capacity * 8 - dataBits;
        dataBits = dataBits + (terminator < 4 ? terminator : 4);
        dataBits = (dataBits + 7) & ~7;
        int pad = 0xEC;
        for (int i = dataBits / 8; i < capacity; i++) {
            data[i] = (byte) pad;
            pad = pad ^ (0xEC ^ 0x11);
        }
    }

    private void appendBits(int value, int count) {
        for (int i = count - 1; i >= 0; i--) {
            int bit = (value >>> i) & 1;
            data[dataBits >>> 3] = (byte) (data[dataBits >>> 3] | (bit << (7 - (dataBits & 7))));
            dataBits = dataBits + 1;
        }
    }

    /** Splits the data into blocks, appends each block's Reed-Solomon codewords and interleaves everything. */
    private void writeErrorCorrection(int row) {
        int blocks = ERROR_CORRECTION_BLOCKS[row];
        int eccLength = ECC_CODEWORDS_PER_BLOCK[row];
        int shortBlocks = blocks - total % blocks;
        int shortData = total / blocks - eccLength;
        int dataTotal = total - eccLength * blocks;
        computeDivisor(eccLength);
        int offset = 0;
        for (int block = 0; block < blocks; block++) {
            int blockData = shortData + (block < shortBlocks ? 0 : 1);
            for (int i = 0; i < eccLength; i++) {
                remainder[i] = 0;
            }
            for (int i = 0; i < blockData; i++) {
                int value = data[offset + i] & 0xFF;
                int position = i < shortData ? i * blocks + block : shortData * blocks + block - shortBlocks;
                codewords[position] = (byte) value;
                divide(value, eccLength);
            }
            for (int i = 0; i < eccLength; i++) {
                codewords[dataTotal + i * blocks + block] = remainder[i];
            }
            offset = offset + blockData;
        }
    }

    /** Builds the Reed-Solomon generator polynomial of {@code degree}, highest coefficient implied. */
    private void computeDivisor(int degree) {
        for (int i = 0; i < degree; i++) {
            divisor[i] = 0;
        }
        divisor[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                int value = multiply(divisor[j] & 0xFF, root);
                if (j + 1 < degree) {
                    value = value ^ (divisor[j + 1] & 0xFF);
                }
                divisor[j] = (byte) value;
            }
            root = multiply(root, 0x02);
        }
    }

    /** Feeds one data codeword into the running polynomial division whose remainder is the block's ECC. */
    private void divide(int value, int degree) {
        int factor = value ^ (remainder[0] & 0xFF);
        for (int i = 0; i + 1 < degree; i++) {
            remainder[i] = remainder[i + 1];
        }
        remainder[degree - 1] = 0;
        for (int i = 0; i < degree; i++) {
            remainder[i] = (byte) (remainder[i] ^ multiply(divisor[i] & 0xFF, factor));
        }
    }

    /** Multiplies in GF(2^8) modulo the QR polynomial {@code x^8 + x^4 + x^3 + x^2 + 1}. */
    private static int multiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = ((z << 1) ^ ((z >>> 7) * 0x11D)) & 0xFF;
            z = z ^ (((y >>> i) & 1) * x);
        }
        return z;
    }
}
