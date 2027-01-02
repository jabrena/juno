package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoFinderModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.TimedSearch;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.Footer;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.JavaLogo;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.LogoFinderViews;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.ResultView;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.SceneView;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.StartView;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.TypesafeLogo;
import io.github.jabrena.juno.util.mvc.ButtonViewRouter;


/**
 * Finds one logo hidden among about 1,500 pink icons on the T-Display-S3. The board first shows the Typesafe logo it
 * will look for and the Java logo, then the scene, and waits; a press of either button starts the search: a JDM1 model answers "logo or other?" for every icon, with the
 * icons split over the subtasks of a {@link java.util.concurrent.StructuredTaskScope}, and the panel marks the icon the
 * model picked, with an inset of the 24x24 grid it saw, and the footer shows how many milliseconds the search took.
 * Another press shows the bare scene again, and the next one searches again. The screens are the
 * {@code TypesafeLogo}, {@code JavaLogo}, {@code StartView} and {@code ResultView} of a {@link ButtonViewRouter}, which polls the buttons and switches views.
 *
 * <p>On the first screen the board loads the model ({@code LOGO.JDM1}) and extracts the icons itself, showing each step
 * on the footer: {@code SceneImage} holds the scene at full resolution as a two-color run-length image in flash, and
 * {@code IconExtractor} finds its icons and turns each into the 24x24 grid the model reads, on structured subtasks: one
 * labels the scene, then four sample the grids. The 110 KB catalog it builds lives in PSRAM; the labeling tables and
 * the scene's row index live in the arena until the extraction ends, hence {@code -Djuno.Xmx=192k}. {@code SceneImage} and the model
 * are built on the host by {@code usecases.ai.dm.logofinder.LogoFinderArtifacts} in the test sources, and a test checks
 * that the board's catalog equals the host's {@code ICONS.BIN}. Buffers are allocated once at startup; the package
 * documentation explains the search step by step.
 *
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinder -Djuno.board=lilygo-t-display-s3 \
 *   -Djuno.dm.model=src/main/resources/ai/dm/logofinder/LOGO.JDM1 -Djuno.Xmx=192k -Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=lilygo-t-display-s3 -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.3.0
 */
@Board(LilygoTDisplayS3Board.class)
public final class LogoFinder {
    /** One frame every 20 ms: the buttons are polled and the result's mark blinks at this pace. */
    private static final int FRAME_MILLIS = 20;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);

        Display display = MCU.getDisplay();
        Clock clock = MCU.getClock();
        LogoFinderModel model = new LogoFinderModel(MCU.getDecisionModel(), clock);
        // The icons are extracted on a virtual thread from now on, while the two opening views are shown.
        model.startExtraction();
        TimedSearch search = new TimedSearch(model, clock);
        SceneView scene = new SceneView(display);
        Footer footer = new Footer(display);

        ButtonViewRouter router = new ButtonViewRouter(FRAME_MILLIS, MCU.getButtons(), clock);
        router.register(LogoFinderViews.LOGO, new TypesafeLogo(router, display, footer));
        router.register(LogoFinderViews.JAVA, new JavaLogo(router, display));
        router.register(LogoFinderViews.START, new StartView(router, model, scene, footer));
        router.register(LogoFinderViews.RESULT, new ResultView(router, model, search, scene, footer));
        router.start(LogoFinderViews.LOGO);
        router.run();
    }
}
