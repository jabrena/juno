package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Extracts the scene icons and maintains
 * their human-readable {@code ICONS.TXT} catalog.
 *
 * @since 0.3.0
 */
public final class LogoFinderSceneArtifacts {
    public static final int GRID = 24;
    static final int MIN_AREA = 40;
    static final int MIN_SIDE = 12;
    static final int MAX_SIDE = 70;

    private LogoFinderSceneArtifacts() {
    }

    public static Scene read(BufferedImage image) {
        Objects.requireNonNull(image, "image");
        IconGrid grid = new IconGrid(GRID);
        ForegroundMask mask = ForegroundMask.pink(image);
        List<IconBox> icons = mask.icons(MIN_AREA, MIN_SIDE, MAX_SIDE);
        List<int[]> features = icons.stream().map(icon -> grid.features(mask, icon)).toList();
        List<IconRecord> records = new ArrayList<>(icons.size());
        for (int index = 0; index < icons.size(); index++) {
            IconBox icon = icons.get(index);
            records.add(new IconRecord(icon.centerX(), icon.centerY(), features.get(index)));
        }
        String text = new IconCatalogText().write(new IconCatalogData(image.getWidth(), image.getHeight(),
                GRID, records));
        return new Scene(image, grid, features, text);
    }

    public record Scene(BufferedImage image, IconGrid grid, List<int[]> features, String catalogText) {
        public Scene {
            features = List.copyOf(features);
        }
    }
}
