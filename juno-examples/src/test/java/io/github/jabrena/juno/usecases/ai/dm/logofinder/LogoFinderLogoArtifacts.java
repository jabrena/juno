package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.ForegroundMask;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogText;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconGrid;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.LogoFinderSceneArtifacts;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Converts the reference logo into the maintained human-readable {@code LOGO.TXT} training artifact. */
public final class LogoFinderLogoArtifacts {
    private LogoFinderLogoArtifacts() {
    }

    public static Logo read(Path path) throws IOException {
        BufferedImage image = readImage(path);
        ForegroundMask mask = ForegroundMask.dark(image);
        IconGrid grid = new IconGrid(LogoFinderSceneArtifacts.GRID);
        return new Logo(mask, text(mask, grid));
    }

    static String text(ForegroundMask mask, IconGrid grid) {
        StringBuilder text = new StringBuilder("; The reference logo on the icon grid: what the model learns to find.\n");
        IconCatalogText.appendGrid(text, new LogoAugmenter(mask, grid, new java.util.Random(LogoFinderArtifacts.SEED)).clean(),
                LogoFinderSceneArtifacts.GRID);
        return text.toString();
    }

    private static BufferedImage readImage(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("not a readable image: " + path);
        }
        return image;
    }

    public record Logo(ForegroundMask mask, String text) {
    }
}
