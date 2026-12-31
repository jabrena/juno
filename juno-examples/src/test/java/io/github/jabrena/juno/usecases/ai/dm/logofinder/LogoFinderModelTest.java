package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.dm.JdmModelCodec;
import io.github.jabrena.juno.dm.QuantizedJdmInference;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconExtractor;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.ForegroundMask;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconBox;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogData;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogText;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconGrid;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconRecord;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.LogoFinderSceneArtifacts;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.SceneImageSource;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.SceneThumbnail;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;

class LogoFinderModelTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path SOURCES = Path.of("src/test/resources/ai/dm/logofinder");
    private static final Path MAIN_SOURCES = Path.of("src/main/resources/ai/dm/logofinder");

    @Test
    void trackedBinaryCatalogIsTheTextCatalogConverted() throws IOException {
        byte[] converted = IconCatalogConverter.convert(Files.readString(MAIN_SOURCES.resolve("ICONS.TXT")));

        assertThat(Files.readAllBytes(RESOURCES.resolve("ai/dm/logofinder/ICONS.BIN"))).isEqualTo(converted);
    }

    @Test
    void trackedIconTextIsProducedFromTheScene() throws IOException {
        var scene = LogoFinderSceneArtifacts.read(ImageIO.read(MAIN_SOURCES.resolve("scene.jpg").toFile()));

        assertThat(Files.readString(MAIN_SOURCES.resolve("ICONS.TXT"))).isEqualTo(scene.catalogText());
    }

    @Test
    void trackedLogoTextIsProducedFromTheReferenceLogo() throws IOException {
        var logo = LogoFinderLogoArtifacts.read(SOURCES.resolve("logo.png"));

        assertThat(Files.readString(SOURCES.resolve("LOGO.TXT"))).isEqualTo(logo.text());
    }

    @Test
    void trackedSceneIsTheOriginalImageShrunkToThePanel() throws IOException {
        BufferedImage scene = ImageIO.read(MAIN_SOURCES.resolve("scene.jpg").toFile());
        byte[] expected = new SceneThumbnail(LogoFinderArtifacts.PANEL_WIDTH, LogoFinderArtifacts.PANEL_HEIGHT).write(scene);

        assertThat(Files.readAllBytes(RESOURCES.resolve("ai/dm/logofinder/SCENE.565"))).isEqualTo(expected);
    }

    @Test
    void trackedSceneImageIsTheSceneAsRunLengthSource() throws IOException {
        BufferedImage scene = ImageIO.read(MAIN_SOURCES.resolve("scene.jpg").toFile());
        String expected = new SceneImageSource(LogoFinderArtifacts.SCENE_IMAGE_PACKAGE).write(scene);

        assertThat(Files.readString(Path.of("src/main/java").resolve(LogoFinderArtifacts.SCENE_IMAGE_SOURCE)))
                .isEqualTo(expected);
    }

    @Test
    void trackedTypesafeLogoIsTheLogoAsPaletteSource() throws IOException {
        String expected = LogoFinderArtifacts.logoImageSource(ImageIO.read(SOURCES.resolve("logo.png").toFile()));

        assertThat(Files.readString(Path.of("src/main/java").resolve(LogoFinderArtifacts.LOGO_IMAGE_SOURCE)))
                .isEqualTo(expected);
    }

    @Test
    void trackedJavaLogoIsJunoApisJavaLogoAsPaletteSource() throws IOException {
        assertThat(Files.readString(Path.of("src/main/java").resolve(LogoFinderArtifacts.JAVA_IMAGE_SOURCE)))
                .isEqualTo(LogoFinderArtifacts.javaImageSource());
    }

    @Test
    void boardExtractionBuildsTheTrackedCatalog() throws IOException {
        byte[] extracted = new IconExtractor().extract();

        assertThat(extracted).isEqualTo(Files.readAllBytes(RESOURCES.resolve("ai/dm/logofinder/ICONS.BIN")));
    }

    /** The board samples the icons in slices on parallel subtasks: any order of the slices gives the same catalog. */
    @Test
    void slicedExtractionBuildsTheTrackedCatalog() throws IOException {
        var extractor = new IconExtractor();
        assertThat(extractor.label()).isTrue();
        for (int slice : new int[] {2, 0, 3, 1}) {
            extractor.sample(slice, 4);
        }

        assertThat(extractor.catalog()).isEqualTo(Files.readAllBytes(RESOURCES.resolve("ai/dm/logofinder/ICONS.BIN")));
        assertThat(extractor.progress()).isEqualTo(100);
    }

    @Test
    void textCatalogRoundTrips() {
        var catalog = new IconCatalogData(40, 30, 2, List.of(new IconRecord(5, 6, new int[] {1, 0, 0, 1})));
        var text = new IconCatalogText();

        String written = text.write(catalog);

        assertThat(written).contains("scene 40 30\ngrid 2\nicon 0 5 6\n#.\n.#\n");
        assertThat(text.parse(written).icons().getFirst().cells()).containsExactly(1, 0, 0, 1);
    }

    @Test
    void gridPacksFeaturesMostSignificantBitFirst() {
        IconGrid grid = new IconGrid(3);
        int[] features = {1, 0, 0, 0, 0, 0, 0, 1, 1};

        assertThat(grid.pack(features)).containsExactly((byte) 0x81, (byte) 0x80);
    }

    @Test
    void iconsJoinStrokesBrokenByAOnePixelGap() {
        boolean[] pixels = new boolean[20 * 20];
        for (int x = 2; x < 18; x++) {
            pixels[5 * 20 + x] = x != 9;
        }
        var mask = new ForegroundMask(pixels, 20, 20);

        assertThat(mask.icons(1, 1, 20)).containsExactly(new IconBox(2, 5, 17, 5, 15));
    }

    @Test
    void gridMarksTheInkCellsOfASquareIcon() {
        boolean[] pixels = new boolean[12 * 12];
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 12; x++) {
                pixels[y * 12 + x] = true;
            }
        }
        var features = new IconGrid(2).features(new ForegroundMask(pixels, 12, 12), new IconBox(0, 0, 11, 11, 72));

        assertThat(features).containsExactly(1, 1, 0, 0);
    }

    /** Replays the board's search over the tracked artifacts: exactly one icon is the logo, the hidden one. */
    @Test
    void trackedModelFlagsOnlyTheHiddenLogo() throws IOException {
        var model = new JdmModelCodec().read(Files.readAllBytes(RESOURCES.resolve("ai/dm/logofinder/LOGO.JDM1")));
        var inference = new QuantizedJdmInference(model);
        List<int[]> found = new ArrayList<>();
        try (InputStream file = Files.newInputStream(RESOURCES.resolve("ai/dm/logofinder/ICONS.BIN"));
                DataInputStream in = new DataInputStream(file)) {
            assertThat(new String(in.readNBytes(4))).isEqualTo("ICN1");
            in.readUnsignedShort();
            in.readUnsignedShort();
            int grid = in.readUnsignedByte();
            int count = in.readUnsignedShort();
            float[] features = new float[grid * grid];
            byte[] packed = new byte[(features.length + 7) / 8];
            for (int icon = 0; icon < count; icon++) {
                int x = in.readUnsignedShort();
                int y = in.readUnsignedShort();
                in.readFully(packed);
                for (int index = 0; index < features.length; index++) {
                    features[index] = (packed[index >> 3] >> (7 - (index & 7))) & 1;
                }
                if (inference.evaluate(features, LogoFinderModelFactory.LEGAL, 2) == LogoFinderModelFactory.LOGO) {
                    found.add(new int[] {x, y});
                }
            }
        }

        assertThat(found).hasSize(1);
        assertThat(found.getFirst()[0]).isBetween(1180, 1192);
        assertThat(found.getFirst()[1]).isBetween(607, 619);
    }
}
