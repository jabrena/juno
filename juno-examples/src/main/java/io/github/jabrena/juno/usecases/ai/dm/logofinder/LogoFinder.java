package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.ai.ModelStatus;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoFinderModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.TimedSearch;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.Footer;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.LogoFinderViews;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.ResultView;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.SceneView;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.StartView;
import io.github.jabrena.juno.util.mvc.ButtonViewRouter;

import java.io.IOException;
import java.io.InputStream;

/**
 * Finds one logo hidden among about 1,500 pink icons on the T-Display-S3. The board shows the scene on its panel and
 * waits; a press of either button starts the search: a JEV1 model answers "logo or other?" for every icon, with the
 * icons split over the subtasks of a {@link java.util.concurrent.StructuredTaskScope}, and the panel marks the icon the
 * model picked, with an inset of the 24x24 grid it saw, and the footer shows how many milliseconds the search took.
 * Another press shows the bare scene again, and the next one searches again. The two screens are the
 * {@code StartView} and {@code ResultView} of a {@link ButtonViewRouter}, which polls the buttons and switches views.
 *
 * <p>The model ({@code LOGO.JEV}), the icon grids ({@code ICONS.BIN}) and the panel-sized scene ({@code SCENE.565})
 * are built on the host by {@code usecases.ai.dm.logofinder.LogoFinderArtifacts} in the test sources; {@code ICONS.BIN} can be converted from the
 * readable {@code ICONS.TXT}. The 112 KB catalog is read into the arena, hence {@code -Djuno.Xmx=144k}. Buffers are
 * allocated once at startup; the package documentation explains the search step by step.
 *
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinder -Djuno.board=lilygo-t-display-s3 \
 *   -Djuno.dm.model=src/main/resources/ai/dm/logofinder/LOGO.JEV -Djuno.Xmx=144k -Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=lilygo-t-display-s3 -Djuno.baudRate=115200
 * }</pre>
 */
@Board(LilygoTDisplayS3Board.class)
public final class LogoFinder {
    /** One frame every 20 ms: the buttons are polled and the result's mark blinks at this pace. */
    private static final int FRAME_MILLIS = 20;
    /** The icon catalog, linked from the tracked resources. */
    private static final String ICONS_RESOURCE = "/ai/dm/logofinder/ICONS.BIN";

    private LogoFinder() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);

        Display display = MCU.getDisplay();
        Footer footer = new Footer(display);
        IconCatalog catalog = loadIcons();

        DecisionModel decisionModel = MCU.getDecisionModel();
        // The build links LOGO.JEV and rejects an invalid one, so begin() fails only when PSRAM has no room for it.
        ModelStatus status = decisionModel.begin();
        if (status != ModelStatus.OK) {
            footer.show("Model not loaded: status " + status.ordinal());
            return;
        }

        LogoFinderModel model = new LogoFinderModel(catalog, decisionModel);
        TimedSearch search = new TimedSearch(model, MCU.getClock());
        SceneView scene = new SceneView(display);
        ButtonViewRouter router = new ButtonViewRouter(FRAME_MILLIS, MCU.getButtons(), MCU.getClock());
        router.register(LogoFinderViews.START, new StartView(router, scene, footer));
        router.register(LogoFinderViews.RESULT, new ResultView(router, search, scene, footer, catalog));
        router.start(LogoFinderViews.START);
        router.run();
    }

    /**
     * scene.jpg -> scene.565, icons.png -> ICONS.BIN
     *
     * Loads the icon catalog into the arena, once at startup. {@code ICONS.BIN} is a tracked resource, built from the
     * images in the test sources by {@code LogoFinderArtifacts}, so the firmware always links it.
     */
    private static IconCatalog loadIcons() throws IOException {
        try (InputStream icons = LogoFinder.class.getResourceAsStream(ICONS_RESOURCE)) {
            if (icons == null) {
                throw new IOException("ICONS.BIN is not linked");
            }
            return IconCatalog.load(icons, icons.available());
        }
    }
}
