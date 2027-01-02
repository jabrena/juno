package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.util.ArrayList;
import java.util.List;

/**
 * The human-readable form of the catalog, {@code ICONS.TXT}: the one to read, diff and debug; {@code ICONS.BIN} is
 * converted from it. Lines starting with {@code ;} are comments.
 *
 * <pre>
 * scene 1671 941
 * grid 24
 * icon 965 1186 613
 * ..........#####.........
 * ... (grid rows of '#' for ink and '.' for background)
 * </pre>
 *
 * <p>The number after {@code icon} is its index, for reading only: the board knows icons by their order.
 *
 * @since 0.3.0
 */
public final class IconCatalogText {
    private static final char INK = '#';
    private static final char BACKGROUND = '.';

    public String write(IconCatalogData catalog) {
        StringBuilder text = new StringBuilder();
        text.append("; Logo finder icon catalog: every scene icon as the JDM1 model sees it. ")
                .append("Convert with IconCatalogConverter into ICONS.BIN.\n");
        text.append("scene ").append(catalog.sceneWidth()).append(' ').append(catalog.sceneHeight()).append('\n');
        text.append("grid ").append(catalog.grid()).append('\n');
        for (int index = 0; index < catalog.icons().size(); index++) {
            IconRecord icon = catalog.icons().get(index);
            text.append("icon ").append(index).append(' ').append(icon.x()).append(' ').append(icon.y()).append('\n');
            appendGrid(text, icon.cells(), catalog.grid());
        }
        return text.toString();
    }

    /** One grid as rows of {@code #} and {@code .}, the shape of {@code LOGO.TXT} and of each icon. */
    public static void appendGrid(StringBuilder text, int[] cells, int grid) {
        for (int row = 0; row < grid; row++) {
            for (int column = 0; column < grid; column++) {
                text.append(cells[row * grid + column] != 0 ? INK : BACKGROUND);
            }
            text.append('\n');
        }
    }

    public IconCatalogData parse(String text) {
        List<String> lines = text.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith(";"))
                .toList();
        int[] scene = numbers(lines, 0, "scene", 2);
        int grid = numbers(lines, 1, "grid", 1)[0];
        List<IconRecord> icons = new ArrayList<>();
        int line = 2;
        while (line < lines.size()) {
            int[] header = numbers(lines, line, "icon", 3);
            if (header[0] != icons.size()) {
                throw new IllegalArgumentException("line '%s': expected icon %d".formatted(lines.get(line), icons.size()));
            }
            int[] cells = new int[grid * grid];
            for (int row = 0; row < grid; row++) {
                int at = line + 1 + row;
                if (at >= lines.size() || lines.get(at).length() != grid) {
                    throw new IllegalArgumentException("icon %d: row %d must have %d cells".formatted(header[0], row, grid));
                }
                String cellsText = lines.get(at);
                for (int column = 0; column < grid; column++) {
                    cells[row * grid + column] = cell(cellsText.charAt(column), header[0], row);
                }
            }
            icons.add(new IconRecord(header[1], header[2], cells));
            line += 1 + grid;
        }
        return new IconCatalogData(scene[0], scene[1], grid, icons);
    }

    private static int cell(char value, int icon, int row) {
        return switch (value) {
            case INK -> 1;
            case BACKGROUND -> 0;
            default -> throw new IllegalArgumentException("icon %d row %d: '%c' is not '#' or '.'".formatted(icon, row, value));
        };
    }

    private static int[] numbers(List<String> lines, int index, String keyword, int count) {
        if (index >= lines.size()) {
            throw new IllegalArgumentException("missing '" + keyword + "' line");
        }
        String[] parts = lines.get(index).split("\\s+");
        if (!parts[0].equals(keyword) || parts.length != count + 1) {
            throw new IllegalArgumentException("line '%s': expected '%s' and %d numbers".formatted(lines.get(index), keyword, count));
        }
        int[] values = new int[count];
        for (int value = 0; value < count; value++) {
            values[value] = Integer.parseInt(parts[value + 1]);
        }
        return values;
    }
}
