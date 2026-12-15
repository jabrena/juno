package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Writes {@code ICONS.BIN}, the board's form of {@code ICONS.TXT}: the header {@code ICN1}, scene width and height
 * (u16), grid size (u8) and icon count (u16), then per icon its center x and y (u16) and its grid cells packed one bit
 * each, most significant bit first. All integers are big-endian.
 */
public final class IconCatalogFile {
    public byte[] write(IconCatalogData catalog) throws IOException {
        IconGrid grid = new IconGrid(catalog.grid());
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
                out.write(grid.pack(icon.cells()));
            }
        }
        return bytes.toByteArray();
    }
}
