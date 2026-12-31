package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.dm.JdmModelCodec;
import io.github.jabrena.juno.dm.QuantizedJdmModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.LogoFinderSceneArtifacts;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.PaletteImageSource;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.SceneImageSource;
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
 *   <li>{@code ai/dm/logofinder/LOGO.JDM1}: the trained detector.</li>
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
    /** The board-side run-length scene, written next to the model classes that draw it and find its icons. */
    static final String SCENE_IMAGE_PACKAGE = "io.github.jabrena.juno.usecases.ai.dm.logofinder.model";
    static final String SCENE_IMAGE_SOURCE = "io/github/jabrena/juno/usecases/ai/dm/logofinder/model/SceneImage.java";
    /** The Typesafe logo the opening view shows, fitting above the footer. */
    static final String LOGO_IMAGE_SOURCE = "io/github/jabrena/juno/usecases/ai/dm/logofinder/view/TypesafeLogoImage.java";
    static final int LOGO_SIDE = 150;

    /** The Java logo the second view shows, from juno-api's {@code JavaLogoImage}, whose source PNG is not tracked. */
    static final String JAVA_IMAGE_SOURCE = "io/github/jabrena/juno/usecases/ai/dm/logofinder/view/JavaLogoImage.java";

    static String javaImageSource() {
        return new PaletteImageSource("io.github.jabrena.juno.usecases.ai.dm.logofinder.view", "JavaLogoImage",
                "juno-api's JavaLogoImage").write(javaLogo(), LOGO_SIDE, LOGO_SIDE);
    }

    /** Draws juno-api's {@code JavaLogoImage} (a palette and (index, length) run pairs) back into an image. */
    static BufferedImage javaLogo() {
        try {
            Class<?> type = io.github.jabrena.juno.util.image.JavaLogoImage.class;
            int[] palette = (int[]) field(type, "PALETTE");
            byte[] data = (byte[]) field(type, "DATA");
            int width = io.github.jabrena.juno.util.image.JavaLogoImage.WIDTH;
            int height = io.github.jabrena.juno.util.image.JavaLogoImage.HEIGHT;
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            int x = 0;
            int y = 0;
            for (int i = 0; i + 1 < data.length && y < height; i += 2) {
                int color = palette[data[i] & 0xFF];
                int rgb = (((color >> 11) & 0x1F) * 255 / 31) << 16 | (((color >> 5) & 0x3F) * 255 / 63) << 8
                        | (color & 0x1F) * 255 / 31;
                int length = data[i + 1] & 0xFF;
                for (int k = 0; k < length && x + k < width; k++) {
                    image.setRGB(x + k, y, rgb);
                }
                x += length;
                if (x >= width) {
                    x = 0;
                    y++;
                }
            }
            return image;
        } catch (ReflectiveOperationException unreadable) {
            throw new IllegalStateException("JavaLogoImage changed its layout", unreadable);
        }
    }

    private static Object field(Class<?> type, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    static String logoImageSource(BufferedImage logo) {
        return new PaletteImageSource("io.github.jabrena.juno.usecases.ai.dm.logofinder.view", "TypesafeLogoImage", "logo.png")
                .write(logo, LOGO_SIDE, LOGO_SIDE);
    }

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

        QuantizedJdmModel model = new LogoFinderModelFactory(scene.grid(), SEED).train(scene.features(), logo.mask());

        byte[] jdm = new JdmModelCodec().write(model);
        Path jdmFile = resources.resolve("ai/dm/logofinder/LOGO.JDM1");
        Path catalogFile = resources.resolve("ai/dm/logofinder/ICONS.BIN");
        Path catalogTextFile = resources.resolve("ai/dm/logofinder/ICONS.TXT");
        Path sceneFile = resources.resolve("ai/dm/logofinder/SCENE.565");
        Path debug = Path.of(args[3]).resolve("ai/dm/logofinder");
        Files.createDirectories(catalogFile.getParent());
        Files.createDirectories(debug);
        Files.writeString(catalogTextFile, scene.catalogText());
        Files.writeString(debug.resolve("LOGO.TXT"), logo.text());
        byte[] catalog = IconCatalogConverter.convert(scene.catalogText());
        Files.write(jdmFile, jdm);
        Files.write(catalogFile, catalog);
        Files.write(sceneFile, new SceneThumbnail(PANEL_WIDTH, PANEL_HEIGHT).write(scene.image()));
        Path sceneImageFile = resources.resolveSibling("java").resolve(SCENE_IMAGE_SOURCE);
        Files.writeString(sceneImageFile, new SceneImageSource(SCENE_IMAGE_PACKAGE).write(scene.image()));
        Path logoImageFile = resources.resolveSibling("java").resolve(LOGO_IMAGE_SOURCE);
        Files.writeString(logoImageFile, logoImageSource(readImage(Path.of(args[1]))));
        Files.writeString(resources.resolveSibling("java").resolve(JAVA_IMAGE_SOURCE), javaImageSource());
        System.out.println(jdmFile + ": " + jdm.length + " bytes; " + catalogFile + ": " + catalog.length + " bytes");
    }

    private static BufferedImage readImage(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) {
            throw new IOException("not a readable image: " + path);
        }
        return image;
    }

}
