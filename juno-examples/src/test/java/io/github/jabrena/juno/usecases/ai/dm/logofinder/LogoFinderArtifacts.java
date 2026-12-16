package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.dm.JevModelCodec;
import io.github.jabrena.juno.dm.QuantizedJevModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogData;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogText;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconRecord;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Builds every tracked artifact of the logo finder from the two original images in the test resources,
 * {@code ai/dm/logofinder/scene.jpg} (the tweet image) and {@code ai/dm/logofinder/logo.png} (the logo):
 *
 * <ul>
 *   <li>{@code ICONS.TXT} (test resources): every scene icon as a grid of {@code #} and {@code .}, to read and debug;</li>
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
    public static final int GRID = 24;
    public static final long SEED = 42L;
    static final int MIN_AREA = 40;
    static final int MIN_SIDE = 12;
    static final int MAX_SIDE = 70;
    /** The T-Display-S3 panel in landscape. */
    static final int PANEL_WIDTH = 320;
    static final int PANEL_HEIGHT = 170;

    private LogoFinderArtifacts() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            throw new IllegalArgumentException("usage: LogoFinderArtifacts <scene image> <logo image> <main resources dir> <test resources dir>");
        }
        BufferedImage scene = read(Path.of(args[0]));
        ForegroundMask logo = ForegroundMask.dark(read(Path.of(args[1])));
        Path resources = Path.of(args[2]);

        IconGrid grid = new IconGrid(GRID);
        ForegroundMask sceneMask = ForegroundMask.pink(scene);
        List<IconBox> icons = sceneMask.icons(MIN_AREA, MIN_SIDE, MAX_SIDE);
        List<int[]> features = icons.stream().map(icon -> grid.features(sceneMask, icon)).toList();
        System.out.println("scene icons: " + icons.size());

        QuantizedJevModel model = new LogoFinderModelFactory(grid, SEED).train(features, logo);
        List<IconRecord> records = new ArrayList<>(icons.size());
        for (int index = 0; index < icons.size(); index++) {
            records.add(new IconRecord(icons.get(index).centerX(), icons.get(index).centerY(), features.get(index)));
        }
        String iconsText = new IconCatalogText().write(new IconCatalogData(scene.getWidth(), scene.getHeight(), GRID,
                records));
        StringBuilder logoText = new StringBuilder("; The reference logo on the icon grid: what the model learns to find.\n");
        IconCatalogText.appendGrid(logoText, new LogoAugmenter(logo, grid, new Random(SEED)).clean(), GRID);

        byte[] jev = new JevModelCodec().write(model);
        Path jevFile = resources.resolve("ai/dm/logofinder/LOGO.JEV");
        Path catalogFile = resources.resolve("ai/dm/logofinder/ICONS.BIN");
        Path sceneFile = resources.resolve("ai/dm/logofinder/SCENE.565");
        Path debug = Path.of(args[3]).resolve("ai/dm/logofinder");
        Files.createDirectories(catalogFile.getParent());
        Files.createDirectories(debug);
        Files.writeString(debug.resolve("ICONS.TXT"), iconsText);
        Files.writeString(debug.resolve("LOGO.TXT"), logoText.toString());
        byte[] catalog = IconCatalogConverter.convert(iconsText);
        Files.write(jevFile, jev);
        Files.write(catalogFile, catalog);
        Files.write(sceneFile, new SceneThumbnail(PANEL_WIDTH, PANEL_HEIGHT).write(scene));
        System.out.println(jevFile + ": " + jev.length + " bytes; " + catalogFile + ": " + catalog.length + " bytes");
    }

    private static BufferedImage read(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("not a readable image: " + path);
        }
        return image;
    }
}
