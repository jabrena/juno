package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.util.List;

/**
 * The scene as the board sees it: its size, the grid side, and every icon's center and cells.
 *
 * @since 0.3.0
 */
public record IconCatalogData(int sceneWidth, int sceneHeight, int grid, List<IconRecord> icons) {
    public IconCatalogData {
        icons = List.copyOf(icons);
        for (IconRecord icon : icons) {
            if (icon.cells().length != grid * grid) {
                throw new IllegalArgumentException("icon at %d,%d has %d cells, not %d"
                        .formatted(icon.x(), icon.y(), icon.cells().length, grid * grid));
            }
        }
    }
}
