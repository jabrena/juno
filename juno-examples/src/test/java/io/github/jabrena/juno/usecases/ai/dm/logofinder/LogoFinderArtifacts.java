package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.dm.JevModelCodec;
import io.github.jabrena.juno.dm.QuantizedJevModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.LogoFinderSceneArtifacts;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.SceneThumbnail;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Coordinates the two focused artifact generators and builds the remaining board resources from the original images,
 * {@code ai/dm/logofinder/scene.jpg} (the tweet image) and {@code ai/dm/logofinder/logo.png} (the logo):
 *
 * <ul>
 *   <li>{@code ICONS.TXT} (main resources): every scene icon as a grid of {@code #} and {@code .}, to read and debug;</li>
 *   <li>{@code LOGO.TXT} (test resources): the reference logo on the same grid;</li>
 *   <li>{@code ai/dm/logofinder/ICONS.BIN}: {@code ICONS.TXT} converted for the board;</li>
 *   <li>{@code ai/dm/logofinder/SCENE.565}: {@code scene.jpg} shrunk to the panel, in RGB565;</li>
 *   <li>{@code ai/dm/logofinder/LOGO.JEV}: the trained detector.</li>
 * </ul>
 *
 * <pre>{@code
 * java -cp <juno-examples test classpath> io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinderArtifacts \
 *   juno-examples/src/main/resources/ai/dm/logofinder/scene.jpg \
 *   juno-examples/src/test/resources/ai/dm/logofinder/logo.png \
 *   juno-examples/src/main/resources juno-examples/src/test/resources
 * }</pre>
 */
public final class LogoFinderArtifacts {
    /** Icons are about 20-30 px, so a 24x24 grid keeps them near full resolution: the logo's outline stays visible. */
    public static final int GRID = LogoFinderSceneArtifacts.GRID;
    public static final long SEED = 42L;
    /** The T-Display-S3 panel in landscape. */
    static final int PANEL_WIDTH = 320;
    static final int PANEL_HEIGHT = 170;

    private LogoFinderArtifacts() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            throw new IllegalArgumentException("usage: LogoFinderArtifacts <scene image> <logo image> <main resources dir> <test resources dir>");
        }
        LogoFinderSceneArtifacts.Scene scene = LogoFinderSceneArtifacts.read(readImage(Path.of(args[0])));
        LogoFinderLogoArtifacts.Logo logo = LogoFinderLogoArtifacts.read(Path.of(args[1]));
        Path resources = Path.of(args[2]);
        System.out.println("scene icons: " + scene.features().size());

        QuantizedJevModel model = new LogoFinderModelFactory(scene.grid(), SEED).train(scene.features(), logo.mask());

        byte[] jev = new JevModelCodec().write(model);
        Path jevFile = resources.resolve("ai/dm/logofinder/LOGO.JEV");
        Path catalogFile = resources.resolve("ai/dm/logofinder/ICONS.BIN");
        Path catalogTextFile = resources.resolve("ai/dm/logofinder/ICONS.TXT");
        Path sceneFile = resources.resolve("ai/dm/logofinder/SCENE.565");
        Path debug = Path.of(args[3]).resolve("ai/dm/logofinder");
        Files.createDirectories(catalogFile.getParent());
        Files.createDirectories(debug);
        Files.writeString(catalogTextFile, scene.catalogText());
        Files.writeString(debug.resolve("LOGO.TXT"), logo.text());
        byte[] catalog = IconCatalogConverter.convert(scene.catalogText());
        Files.write(jevFile, jev);
        Files.write(catalogFile, catalog);
        Files.write(sceneFile, new SceneThumbnail(PANEL_WIDTH, PANEL_HEIGHT).write(scene.image()));
        System.out.println(jevFile + ": " + jev.length + " bytes; " + catalogFile + ": " + catalog.length + " bytes");
    }

    private static BufferedImage readImage(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("not a readable image: " + path);
        }
        return image;
    }

}
