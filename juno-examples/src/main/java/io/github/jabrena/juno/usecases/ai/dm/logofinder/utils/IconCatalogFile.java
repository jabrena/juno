package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Writes {@code ICONS.BIN}, the board's form of {@code ICONS.TXT}: the header {@code ICN1}, scene width and height
 * (u16), grid size (u8) and icon count (u16), then per icon its center x and y (u16) and its grid cells packed one bit
 * each, most significant bit first. All integers are big-endian.
 *
 * @since 0.3.0
 */
public final class IconCatalogFile {
    public byte[] write(IconCatalogData catalog) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeBytes("ICN1");
            out.writeShort(catalog.sceneWidth());
            out.writeShort(catalog.sceneHeight());
            out.writeByte(catalog.grid());
            out.writeShort(catalog.icons().size());
            for (IconRecord icon : catalog.icons()) {
                out.writeShort(icon.x());
                out.writeShort(icon.y());
                out.write(pack(icon.cells()));
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] pack(int[] cells) {
        byte[] packed = new byte[(cells.length + 7) / 8];
        for (int index = 0; index < cells.length; index++) {
            if (cells[index] != 0) {
                packed[index >> 3] |= (byte) (0x80 >>> (index & 7));
            }
        }
        return packed;
    }
}
