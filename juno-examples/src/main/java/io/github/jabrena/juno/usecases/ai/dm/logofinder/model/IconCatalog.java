package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import java.io.IOException;
import java.io.InputStream;

/**
 * The scene's icons, read once from the linked {@code ICONS.BIN}: per icon its center in scene pixels and its grid
 * cells packed one bit each. A search unpacks one icon at a time into a feature buffer the caller owns.
 */
public final class IconCatalog {
    private static final int HEADER_BYTES = 11;
    private static final int CENTER_BYTES = 4;

    private final byte[] bytes;
    private final int sceneWidth;
    private final int sceneHeight;
    private final int grid;
    private final int count;
    private final int recordBytes;

    private IconCatalog(byte[] bytes) {
        this.bytes = bytes;
        this.sceneWidth = u16(4);
        this.sceneHeight = u16(6);
        this.grid = bytes[8] & 0xFF;
        this.count = u16(9);
        this.recordBytes = CENTER_BYTES + (grid * grid + 7) / 8;
    }

    /** Reads the whole catalog, or returns {@code null} when it is missing, truncated or not {@code ICN1}. */
    public static IconCatalog load(InputStream input, int size) throws IOException {
        byte[] bytes = new byte[size];
        int offset = 0;
        while (offset < size) {
            int read = input.read(bytes, offset, size - offset);
            if (read <= 0) {
                return null;
            }
            offset += read;
        }
        if (size < HEADER_BYTES || bytes[0] != 'I' || bytes[1] != 'C' || bytes[2] != 'N' || bytes[3] != '1') {
            return null;
        }
        return new IconCatalog(bytes);
    }

    public int sceneWidth() {
        return sceneWidth;
    }

    public int sceneHeight() {
        return sceneHeight;
    }

    public int grid() {
        return grid;
    }

    public int count() {
        return count;
    }

    public int centerX(int icon) {
        return u16(HEADER_BYTES + icon * recordBytes);
    }

    public int centerY(int icon) {
        return u16(HEADER_BYTES + icon * recordBytes + 2);
    }

    /** Unpacks icon {@code icon}'s cells into {@code features}: 1 for ink, 0 for background. */
    public void features(int icon, int[] features) {
        int bits = HEADER_BYTES + icon * recordBytes + CENTER_BYTES;
        int cells = grid * grid;
        for (int cell = 0; cell < cells; cell++) {
            features[cell] = (bytes[bits + (cell >> 3)] >> (7 - (cell & 7))) & 1;
        }
    }

    private int u16(int offset) {
        return ((bytes[offset] & 0xFF) << 8) | (bytes[offset + 1] & 0xFF);
    }
}
