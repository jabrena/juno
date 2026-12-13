package io.github.jabrena.juno.util.qr;

import io.github.jabrena.juno.hardware.display.Display;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("QrCode")
class QrCodeTest {

    /** Byte-mode capacities from ISO/IEC 18004 Table 7, versions 1-10, rows L, M, Q, H. */
    private static final int[][] BYTE_CAPACITY = {
        {17, 32, 53, 78, 106, 134, 154, 192, 230, 271},
        {14, 26, 42, 62, 84, 106, 122, 152, 180, 213},
        {11, 20, 32, 46, 60, 74, 86, 108, 130, 151},
        {7, 14, 24, 34, 44, 58, 64, 84, 98, 119},
    };

    /** Blocks per version 1-10 (ISO/IEC 18004 Table 9), rows L, M, Q, H. */
    private static final int[][] BLOCKS = {
        {1, 1, 1, 1, 1, 2, 2, 2, 2, 4},
        {1, 1, 1, 2, 2, 4, 4, 4, 5, 5},
        {1, 1, 2, 2, 4, 4, 6, 6, 8, 8},
        {1, 1, 2, 4, 4, 4, 5, 6, 8, 8},
    };

    /** Total codewords per version 1-10 (ISO/IEC 18004 Table 1). */
    private static final int[] TOTAL_CODEWORDS = {26, 44, 70, 100, 134, 172, 196, 242, 292, 346};

    /** Alignment-pattern centers per version 1-10 (ISO/IEC 18004 Annex E). */
    private static final int[][] ALIGNMENT = {
        {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}, {6, 22, 38}, {6, 24, 42}, {6, 26, 46}, {6, 28, 50},
    };

    private static final int[] FORMAT_LEVEL_BITS = {1, 0, 3, 2};

    @ParameterizedTest
    @EnumSource(QrErrorCorrection.class)
    @DisplayName("Picks the smallest version whose byte capacity holds the payload, up to version 10")
    void shouldPickTheSmallestVersionForTheCapacity(QrErrorCorrection level) {
        QrCode qr = new QrCode();
        int[] capacities = BYTE_CAPACITY[level.ordinal()];
        for (int version = 1; version <= 10; version++) {
            byte[] fits = filled(capacities[version - 1]);
            assertThat(qr.encode(fits, fits.length, level)).isTrue();
            assertThat(qr.version()).isEqualTo(version);
            assertThat(qr.size()).isEqualTo(4 * version + 17);
            assertThat(decode(qr)).isEqualTo(fits);
            if (version < 10) {
                byte[] overflows = filled(capacities[version - 1] + 1);
                assertThat(qr.encode(overflows, overflows.length, level)).isTrue();
                assertThat(qr.version()).isEqualTo(version + 1);
                assertThat(decode(qr)).isEqualTo(overflows);
            }
        }
        byte[] tooLong = filled(capacities[9] + 1);
        assertThat(qr.encode(tooLong, tooLong.length, level)).isFalse();
        assertThat(qr.size()).isZero();
    }

    @Test
    @DisplayName("Encodes text and URLs as UTF-8 that decodes back to the same text")
    void shouldRoundTripText() {
        QrCode qr = new QrCode();
        for (String text : List.of("", "Hello, Juno!", "https://jabrena.github.io/juno/", "Año 2026 — 🤖 ok")) {
            assertThat(qr.encodeText(text, QrErrorCorrection.MEDIUM)).isTrue();
            assertThat(new String(decode(qr), StandardCharsets.UTF_8)).isEqualTo(text);
        }
    }

    @Test
    @DisplayName("Encodes Wi-Fi join payloads with escaped special characters")
    void shouldEncodeWifiPayloads() {
        QrCode qr = new QrCode();

        assertThat(qr.encodeWifi("Juno-Setup", "s3cret;pass", QrErrorCorrection.MEDIUM)).isTrue();
        assertThat(new String(decode(qr), StandardCharsets.UTF_8))
                .isEqualTo("WIFI:T:WPA;S:Juno-Setup;P:s3cret\\;pass;;");

        assertThat(qr.encodeWifi("Café \"A:B\",\\", "", QrErrorCorrection.LOW)).isTrue();
        assertThat(new String(decode(qr), StandardCharsets.UTF_8))
                .isEqualTo("WIFI:T:nopass;S:Café \\\"A\\:B\\\"\\,\\\\;;");
    }

    @Test
    @DisplayName("Rejects text longer than the largest symbol holds")
    void shouldRejectOversizedText() {
        QrCode qr = new QrCode();

        assertThat(qr.encodeText("x".repeat(272), QrErrorCorrection.LOW)).isFalse();
        assertThat(qr.encodeWifi("ssid", "p".repeat(300), QrErrorCorrection.LOW)).isFalse();
        assertThat(qr.size()).isZero();
        assertThat(qr.isDark(0, 0)).isFalse();
    }

    @Test
    @DisplayName("Draws the quiet zone in the light color and merges each row's dark modules into runs")
    void shouldDrawRunsInsideTheQuietZone() {
        QrCode qr = new QrCode();
        qr.encodeText("Juno", QrErrorCorrection.LOW);
        RecordingDisplay display = new RecordingDisplay(200, 200);

        qr.draw(display, 10, 20, 3);

        int side = qr.pixelSize(3);
        assertThat(side).isEqualTo((21 + 8) * 3);
        assertThat(display.rects.getFirst()).containsExactly(10, 20, side, side, Display.WHITE);
        int origin = 4 * 3;
        for (int y = 0; y < qr.size(); y++) {
            for (int x = 0; x < qr.size(); x++) {
                assertThat(display.pixel(10 + origin + x * 3 + 1, 20 + origin + y * 3 + 1))
                        .isEqualTo(qr.isDark(x, y) ? Display.BLACK : Display.WHITE);
            }
        }
        assertThat(display.pixel(10, 20)).isEqualTo(Display.WHITE);
        assertThat(qr.scaleToFit(135)).isEqualTo(4);
    }

    @Test
    @DisplayName("Draws nothing before a symbol is encoded")
    void shouldDrawNothingWithoutASymbol() {
        RecordingDisplay display = new RecordingDisplay(10, 10);

        new QrCode().draw(display, 0, 0, 2);

        assertThat(display.rects).isEmpty();
    }

    // ---- an independent decoder: structure checks, unmasking, de-interleaving, Reed-Solomon syndromes ----------

    private static byte[] filled(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) (i * 37 + 11);
        }
        return bytes;
    }

    private static byte[] decode(QrCode qr) {
        int size = qr.size();
        int version = qr.version();
        assertThat(size).isEqualTo(4 * version + 17);
        assertFinder(qr, 0, 0);
        assertFinder(qr, size - 7, 0);
        assertFinder(qr, 0, size - 7);
        for (int i = 8; i < size - 8; i++) {
            assertThat(qr.isDark(i, 6)).isEqualTo(i % 2 == 0);
            assertThat(qr.isDark(6, i)).isEqualTo(i % 2 == 0);
        }
        assertThat(qr.isDark(8, size - 8)).as("dark module").isTrue();

        int format = readFormat(qr);
        int levelBits = format >>> 3;
        int mask = format & 7;
        int level = 0;
        while (FORMAT_LEVEL_BITS[level] != levelBits) {
            level++;
        }
        if (version >= 7) {
            assertVersionInformation(qr, version);
        }
        boolean[][] reserved = reserved(size, version);
        int total = TOTAL_CODEWORDS[version - 1];
        int[] stream = new int[total];
        int index = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            int pair = right > 6 ? (size - 1 - right) / 2 : (size - 2 - right) / 2;
            boolean upward = pair % 2 == 0;
            for (int vertical = 0; vertical < size; vertical++) {
                int y = upward ? size - 1 - vertical : vertical;
                for (int column = right; column >= right - 1; column--) {
                    if (reserved[y][column] || index >= total * 8) {
                        continue;
                    }
                    boolean dark = qr.isDark(column, y) ^ maskBit(mask, column, y);
                    if (dark) {
                        stream[index / 8] |= 0x80 >>> (index % 8);
                    }
                    index++;
                }
            }
        }
        assertThat(index).isEqualTo(total * 8);

        int blocks = BLOCKS[level][version - 1];
        int dataTotal = dataCodewords(level, version);
        int eccLength = (total - dataTotal) / blocks;
        int shortBlocks = blocks - total % blocks;
        int shortData = total / blocks - eccLength;
        List<Integer> data = new ArrayList<>();
        int dataIndex = 0;
        int[][] blockData = new int[blocks][];
        for (int b = 0; b < blocks; b++) {
            blockData[b] = new int[shortData + (b < shortBlocks ? 0 : 1)];
        }
        for (int i = 0; i <= shortData; i++) {
            for (int b = 0; b < blocks; b++) {
                if (i < blockData[b].length) {
                    blockData[b][i] = stream[dataIndex++];
                }
            }
        }
        assertThat(dataIndex).isEqualTo(dataTotal);
        for (int b = 0; b < blocks; b++) {
            int[] codeword = new int[blockData[b].length + eccLength];
            System.arraycopy(blockData[b], 0, codeword, 0, blockData[b].length);
            for (int i = 0; i < eccLength; i++) {
                codeword[blockData[b].length + i] = stream[dataTotal + i * blocks + b];
            }
            assertSyndromesAreZero(codeword, eccLength);
            for (int value : blockData[b]) {
                data.add(value);
            }
        }
        return parseByteSegment(data, version);
    }

    private static int dataCodewords(int level, int version) {
        int capacity = BYTE_CAPACITY[level][version - 1];
        int bits = 4 + (version < 10 ? 8 : 16) + capacity * 8;
        return (bits + 7) / 8;
    }

    private static byte[] parseByteSegment(List<Integer> data, int version) {
        int bit = 0;
        assertThat(read(data, bit, 4)).as("byte mode").isEqualTo(4);
        bit += 4;
        int countBits = version < 10 ? 8 : 16;
        int length = read(data, bit, countBits);
        bit += countBits;
        byte[] result = new byte[length];
        for (int i = 0; i < length; i++) {
            result[i] = (byte) read(data, bit, 8);
            bit += 8;
        }
        int capacityBits = data.size() * 8;
        int terminator = Math.min(4, capacityBits - bit);
        assertThat(read(data, bit, terminator)).as("terminator").isZero();
        int pad = (bit + terminator + 7) / 8;
        for (int i = pad; i < data.size(); i++) {
            assertThat(data.get(i)).isEqualTo((i - pad) % 2 == 0 ? 0xEC : 0x11);
        }
        return result;
    }

    private static int read(List<Integer> data, int from, int count) {
        int value = 0;
        for (int i = from; i < from + count; i++) {
            value = value << 1 | (data.get(i / 8) >>> (7 - i % 8)) & 1;
        }
        return value;
    }

    private static void assertSyndromesAreZero(int[] codeword, int eccLength) {
        for (int i = 0; i < eccLength; i++) {
            int alpha = power(i);
            int syndrome = 0;
            for (int value : codeword) {
                syndrome = gfMultiply(syndrome, alpha) ^ value;
            }
            assertThat(syndrome).as("syndrome %d", i).isZero();
        }
    }

    private static int power(int exponent) {
        int value = 1;
        for (int i = 0; i < exponent; i++) {
            value = gfMultiply(value, 2);
        }
        return value;
    }

    private static int gfMultiply(int a, int b) {
        int result = 0;
        int x = a;
        int y = b;
        while (y != 0) {
            if ((y & 1) != 0) {
                result ^= x;
            }
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11D;
            }
            y >>>= 1;
        }
        return result;
    }

    private static boolean maskBit(int mask, int x, int y) {
        return switch (mask) {
            case 0 -> (y + x) % 2 == 0;
            case 1 -> y % 2 == 0;
            case 2 -> x % 3 == 0;
            case 3 -> (y + x) % 3 == 0;
            case 4 -> (y / 2 + x / 3) % 2 == 0;
            case 5 -> (y * x) % 2 + (y * x) % 3 == 0;
            case 6 -> ((y * x) % 2 + (y * x) % 3) % 2 == 0;
            default -> ((y + x) % 2 + (y * x) % 3) % 2 == 0;
        };
    }

    private static void assertFinder(QrCode qr, int left, int top) {
        for (int dy = 0; dy < 7; dy++) {
            for (int dx = 0; dx < 7; dx++) {
                boolean ring = dx == 0 || dy == 0 || dx == 6 || dy == 6;
                boolean core = dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4;
                assertThat(qr.isDark(left + dx, top + dy)).isEqualTo(ring || core);
            }
        }
    }

    /** Reads both format copies, checks they agree and are a valid BCH codeword, returns level bits and mask. */
    private static int readFormat(QrCode qr) {
        int size = qr.size();
        int first = 0;
        int[][] firstCopy = {{8, 0}, {8, 1}, {8, 2}, {8, 3}, {8, 4}, {8, 5}, {8, 7}, {8, 8}, {7, 8}, {5, 8},
            {4, 8}, {3, 8}, {2, 8}, {1, 8}, {0, 8}};
        for (int i = 0; i < 15; i++) {
            if (qr.isDark(firstCopy[i][0], firstCopy[i][1])) {
                first |= 1 << i;
            }
        }
        int second = 0;
        for (int i = 0; i < 8; i++) {
            if (qr.isDark(size - 1 - i, 8)) {
                second |= 1 << i;
            }
        }
        for (int i = 8; i < 15; i++) {
            if (qr.isDark(8, size - 15 + i)) {
                second |= 1 << i;
            }
        }
        assertThat(second).isEqualTo(first);
        for (int candidate = 0; candidate < 32; candidate++) {
            if ((bch(candidate, 10, 0x537) ^ 0x5412) == first) {
                return candidate;
            }
        }
        throw new AssertionError("format information is not a valid codeword: " + Integer.toBinaryString(first));
    }

    private static void assertVersionInformation(QrCode qr, int version) {
        int expected = bch(version, 12, 0x1F25);
        int size = qr.size();
        for (int i = 0; i < 18; i++) {
            boolean dark = ((expected >>> i) & 1) != 0;
            assertThat(qr.isDark(size - 11 + i % 3, i / 3)).isEqualTo(dark);
            assertThat(qr.isDark(i / 3, size - 11 + i % 3)).isEqualTo(dark);
        }
    }

    private static int bch(int value, int degree, int generator) {
        int remainder = value << degree;
        for (int bit = 30; bit >= degree; bit--) {
            if ((remainder >>> bit & 1) != 0) {
                remainder ^= generator << (bit - degree);
            }
        }
        return value << degree | remainder;
    }

    private static boolean[][] reserved(int size, int version) {
        boolean[][] reserved = new boolean[size][size];
        mark(reserved, 0, 0, 9, 9);
        mark(reserved, size - 8, 0, 8, 9);
        mark(reserved, 0, size - 8, 9, 8);
        mark(reserved, 6, 0, 1, size);
        mark(reserved, 0, 6, size, 1);
        int[] centers = ALIGNMENT[version - 1];
        for (int cy : centers) {
            for (int cx : centers) {
                boolean overlapsFinder = (cx < 9 && cy < 9) || (cx < 9 && cy > size - 9) || (cx > size - 9 && cy < 9);
                if (!overlapsFinder) {
                    mark(reserved, cx - 2, cy - 2, 5, 5);
                }
            }
        }
        if (version >= 7) {
            mark(reserved, size - 11, 0, 3, 6);
            mark(reserved, 0, size - 11, 6, 3);
        }
        return reserved;
    }

    private static void mark(boolean[][] reserved, int left, int top, int width, int height) {
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) {
                reserved[y][x] = true;
            }
        }
    }

    /** A pixel-level display double that remembers every filled rectangle. */
    private static final class RecordingDisplay implements Display {
        private final int width;
        private final int height;
        private final int[] pixels;
        final List<int[]> rects = new ArrayList<>();

        RecordingDisplay(int width, int height) {
            this.width = width;
            this.height = height;
            this.pixels = new int[width * height];
        }

        int pixel(int x, int y) {
            return pixels[y * width + x];
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public void fillScreen(int color) {
            fillRect(0, 0, width, height, color);
        }

        @Override
        public void drawPixel(int x, int y, int color) {
            fillRect(x, y, 1, 1, color);
        }

        @Override
        public void fillRect(int x, int y, int w, int h, int color) {
            rects.add(new int[] {x, y, w, h, color});
            for (int yy = Math.max(0, y); yy < Math.min(height, y + h); yy++) {
                for (int xx = Math.max(0, x); xx < Math.min(width, x + w); xx++) {
                    pixels[yy * width + xx] = color;
                }
            }
        }

        @Override
        public void setCursor(int x, int y) {
        }

        @Override
        public void setTextColor(int foreground, int background) {
        }

        @Override
        public void setTextSize(int size) {
        }

        @Override
        public void print(char character) {
        }

        @Override
        public void print(String text) {
        }

        @Override
        public void println(String text) {
        }
    }
}
