package io.github.jabrena.juno.util.qr;

import io.github.jabrena.juno.hardware.display.Display;

/**
 * A QR code encoder that runs on the board and draws on any {@link Display}. It encodes text, a URL, or the Wi-Fi
 * join payload phone cameras recognize ({@link #encodeWifi}) in byte mode, choosing the smallest symbol from version
 * {@value #MIN_VERSION} (21x21 modules) to version {@value #MAX_VERSION} (57x57), which holds up to
 * {@value #MAX_DATA_BYTES} bytes at {@link QrErrorCorrection#LOW}. The mask is chosen with the standard penalty rules.
 *
 * <p>An instance owns every buffer it needs (about 1.9 KB), allocated once by the constructor: create it at startup
 * and reuse it, because {@code encode*} and {@link #draw} allocate nothing. Encoding again replaces the previous
 * symbol.
 *
 * <pre>{@code
 * QrCode qr = new QrCode();
 * if (qr.encodeText("https://example.com", QrErrorCorrection.MEDIUM)) {
 *     qr.draw(display, 0, 0, qr.scaleToFit(display.height()));
 * }
 * }</pre>
 *
 * @since 0.3.0
 */
public final class QrCode {
    /** The smallest symbol version, 21x21 modules. */
    public static final int MIN_VERSION = 1;

    /** The largest symbol version this encoder produces, 57x57 modules. */
    public static final int MAX_VERSION = 10;

    /** The side of the largest symbol in modules. */
    public static final int MAX_SIZE = QrMatrix.MAX_SIZE;

    /** The most payload bytes one symbol holds: version 10 at {@link QrErrorCorrection#LOW}. */
    public static final int MAX_DATA_BYTES = 271;

    /** The light margin, in modules, that {@link #draw} paints around the symbol so scanners can find it. */
    public static final int QUIET_ZONE = 4;

    private final byte[] payload = new byte[MAX_DATA_BYTES];
    private final QrCodewords codewords = new QrCodewords();
    private final QrMatrix matrix = new QrMatrix();
    private int version;
    private int size;

    /** Allocates the encoder's buffers. No symbol is encoded yet: {@link #size()} is {@code 0}. */
    public QrCode() {
    }

    /**
     * Encodes {@code text} (plain text or a URL) as UTF-8. Returns {@code false}, leaving no symbol, when the text
     * needs more than {@value #MAX_DATA_BYTES} bytes or does not fit version {@value #MAX_VERSION} at {@code level}.
     */
    public boolean encodeText(String text, QrErrorCorrection level) {
        return encodePayload(appendUtf8(text, 0, false), level);
    }

    /**
     * Encodes the Wi-Fi network phone cameras offer to join: {@code WIFI:T:WPA;S:<ssid>;P:<password>;;}, or
     * {@code T:nopass} without a password field when {@code password} is empty. The characters {@code \ ; , " :} in
     * the SSID and password are escaped with a backslash. Returns {@code false}, leaving no symbol, when the payload
     * does not fit.
     */
    public boolean encodeWifi(String ssid, String password, QrErrorCorrection level) {
        boolean open = password.length() == 0;
        int length = appendUtf8(open ? "WIFI:T:nopass;S:" : "WIFI:T:WPA;S:", 0, false);
        length = appendUtf8(ssid, length, true);
        if (!open) {
            length = appendUtf8(";P:", length, false);
            length = appendUtf8(password, length, true);
        }
        return encodePayload(appendUtf8(";;", length, false), level);
    }

    /**
     * Encodes {@code bytes[0..length)} in byte mode. Returns {@code false}, leaving no symbol, when the bytes do not
     * fit version {@value #MAX_VERSION} at {@code level}.
     */
    public boolean encode(byte[] bytes, int length, QrErrorCorrection level) {
        size = 0;
        version = 0;
        if (length < 0 || length > bytes.length || length > MAX_DATA_BYTES) {
            return false;
        }
        int chosen = MIN_VERSION;
        while (chosen <= MAX_VERSION && !QrCodewords.fits(chosen, level, length)) {
            chosen = chosen + 1;
        }
        if (chosen > MAX_VERSION) {
            return false;
        }
        codewords.build(bytes, length, chosen, level);
        matrix.build(codewords, chosen, level);
        version = chosen;
        size = 4 * chosen + 17;
        return true;
    }

    /** The symbol's version, {@value #MIN_VERSION} to {@value #MAX_VERSION}, or {@code 0} when nothing is encoded. */
    public int version() {
        return version;
    }

    /** The symbol's side in modules, without the quiet zone, or {@code 0} when nothing is encoded. */
    public int size() {
        return size;
    }

    /** Whether the module at column {@code x}, row {@code y} is dark; {@code false} outside the symbol. */
    public boolean isDark(int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size && matrix.isDark(x, y);
    }

    /** The side in pixels {@link #draw} covers, quiet zone included, at {@code scale} pixels per module. */
    public int pixelSize(int scale) {
        return (size + 2 * QUIET_ZONE) * scale;
    }

    /** The largest scale whose drawing, quiet zone included, fits in {@code pixels}; at least {@code 1}. */
    public int scaleToFit(int pixels) {
        int scale = pixels / (size + 2 * QUIET_ZONE);
        return scale < 1 ? 1 : scale;
    }

    /** Draws the symbol black on white with its top-left quiet-zone corner at ({@code x}, {@code y}). */
    public void draw(Display display, int x, int y, int scale) {
        draw(display, x, y, scale, Display.BLACK, Display.WHITE);
    }

    /**
     * Draws the symbol, quiet zone included, with its top-left corner at ({@code x}, {@code y}) and {@code scale}
     * pixels per module; each row's adjacent dark modules become one rectangle. Scanners need {@code dark} to be
     * darker than {@code light}. It draws nothing when no symbol is encoded, and does not call
     * {@link Display#flush()}.
     */
    public void draw(Display display, int x, int y, int scale, int dark, int light) {
        if (size == 0) {
            return;
        }
        int side = pixelSize(scale);
        display.fillRect(x, y, side, side, light);
        int originX = x + QUIET_ZONE * scale;
        int originY = y + QUIET_ZONE * scale;
        for (int row = 0; row < size; row++) {
            int column = 0;
            while (column < size) {
                if (!matrix.isDark(column, row)) {
                    column = column + 1;
                    continue;
                }
                int start = column;
                while (column < size && matrix.isDark(column, row)) {
                    column = column + 1;
                }
                display.fillRect(originX + start * scale, originY + row * scale, (column - start) * scale, scale,
                        dark);
            }
        }
    }

    private boolean encodePayload(int length, QrErrorCorrection level) {
        if (length < 0) {
            size = 0;
            version = 0;
            return false;
        }
        return encode(payload, length, level);
    }

    /**
     * Appends {@code text} as UTF-8 to {@link #payload} at {@code position}, escaping Wi-Fi special characters when
     * asked. Returns the new length, or {@code -1} when {@code position} already is or the text would run past the
     * buffer.
     */
    private int appendUtf8(String text, int position, boolean escape) {
        int at = position;
        int count = text.length();
        for (int i = 0; i < count && at >= 0; i++) {
            int c = text.charAt(i);
            if (escape && (c == '\\' || c == ';' || c == ',' || c == '"' || c == ':')) {
                at = put(at, '\\');
            }
            if (c < 0x80) {
                at = put(at, c);
            } else if (c < 0x800) {
                at = put(put(at, 0xC0 | (c >>> 6)), 0x80 | (c & 0x3F));
            } else if (isSurrogatePair(text, i)) {
                int codePoint = 0x10000 + ((c - 0xD800) << 10) + (text.charAt(i + 1) - 0xDC00);
                i = i + 1;
                at = put(put(at, 0xF0 | (codePoint >>> 18)), 0x80 | ((codePoint >>> 12) & 0x3F));
                at = put(put(at, 0x80 | ((codePoint >>> 6) & 0x3F)), 0x80 | (codePoint & 0x3F));
            } else {
                at = put(put(at, 0xE0 | (c >>> 12)), 0x80 | ((c >>> 6) & 0x3F));
                at = put(at, 0x80 | (c & 0x3F));
            }
        }
        return at;
    }

    private static boolean isSurrogatePair(String text, int index) {
        int high = text.charAt(index);
        if (high < 0xD800 || high >= 0xDC00 || index + 1 >= text.length()) {
            return false;
        }
        int low = text.charAt(index + 1);
        return low >= 0xDC00 && low < 0xE000;
    }

    /** Stores one payload byte at {@code position}; returns the next position, or {@code -1} when it does not fit. */
    private int put(int position, int value) {
        if (position < 0 || position >= MAX_DATA_BYTES) {
            return -1;
        }
        payload[position] = (byte) value;
        return position + 1;
    }
}
