package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogData;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogText;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconRecord;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Extracts the scene icons and maintains their human-readable {@code ICONS.TXT} catalog. */
public final class LogoFinderSceneArtifacts {
    static final int MIN_AREA = 40;
    static final int MIN_SIDE = 12;
    static final int MAX_SIDE = 70;

    private LogoFinderSceneArtifacts() {
    }

    public static Scene read(Path path) throws IOException {
        BufferedImage image = readImage(path);
        IconGrid grid = new IconGrid(LogoFinderArtifacts.GRID);
        ForegroundMask mask = ForegroundMask.pink(image);
        List<IconBox> icons = mask.icons(MIN_AREA, MIN_SIDE, MAX_SIDE);
        List<int[]> features = icons.stream().map(icon -> grid.features(mask, icon)).toList();
        List<IconRecord> records = new ArrayList<>(icons.size());
        for (int index = 0; index < icons.size(); index++) {
            IconBox icon = icons.get(index);
            records.add(new IconRecord(icon.centerX(), icon.centerY(), features.get(index)));
        }
        String text = new IconCatalogText().write(new IconCatalogData(image.getWidth(), image.getHeight(),
                LogoFinderArtifacts.GRID, records));
        return new Scene(image, grid, features, text);
    }

    private static BufferedImage readImage(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("not a readable image: " + path);
        }
        return image;
    }

    public record Scene(BufferedImage image, IconGrid grid, List<int[]> features, String catalogText) {
        public Scene {
            features = List.copyOf(features);
        }
    }
}
