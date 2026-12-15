package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.ai.ModelStatus;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutionException;

/**
 * Finds one logo hidden among about 1,500 pink icons on the T-Display-S3. The board shows the scene on its panel and
 * waits; a press of either button starts the search: a JEV1 model answers "logo or other?" for every icon, with the
 * icons split over the subtasks of a {@link java.util.concurrent.StructuredTaskScope}, and the panel marks the icon the
 * model picked, with an inset of the 24x24 grid it saw. Serial prints the timing and the logo's position in scene
 * pixels; the footer shows how many milliseconds the search took. Another press shows the bare scene again, and
 * the next one searches again.
 *
 * <p>The model ({@code LOGO.JEV}), the icon grids ({@code ICONS.BIN}) and the panel-sized scene ({@code SCENE.565})
 * are built on the host by {@code usecases.ai.dm.logofinder.LogoFinderArtifacts} in the test sources; {@code ICONS.BIN} is converted from the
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
    /** Searches per timing: one pass over 1,500 icons takes only milliseconds. */
    private static final int RUNS = 5;
    private static final int POLL_MILLIS = 20;
    private static final int BLINK_MILLIS = 400;
    private static final int MARK = Display.color(0, 255, 255);
    private static final int MARK_DIM = Display.color(0, 96, 96);
    private static final int TEXT = Display.color(255, 255, 255);

    private final Display display;
    private final Button[] buttons;
    private final Clock clock;
    private final SceneView view;
    private final IconCatalog catalog;
    private final LogoSearch search;
    private final int[] inset;
    /** The last search's average time, in microseconds, split over the structured scope. */
    private int parallelMicros;

    private LogoFinder(Display display, Button[] buttons, Clock clock, SceneView view, IconCatalog catalog,
            DecisionModel model) {
        this.display = display;
        this.buttons = buttons;
        this.clock = clock;
        this.view = view;
        this.catalog = catalog;
        this.search = new LogoSearch(catalog, model);
        this.inset = new int[catalog.grid() * catalog.grid()];
    }

    public static void main(String[] args) throws IOException, InterruptedException, ExecutionException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Display display = MCU.getDisplay();
        SceneView view = new SceneView(display);
        IconCatalog catalog;
        try (InputStream icons = LogoFinder.class.getResourceAsStream("/ai/dm/logofinder/ICONS.BIN")) {
            catalog = icons == null ? null : IconCatalog.load(icons, icons.available());
        }
        DecisionModel model = MCU.getDecisionModel();
        ModelStatus status = model.begin();
        if (catalog == null || status != ModelStatus.OK) {
            while (true) {
                Serial.print("logo finder not ready: icons ");
                Serial.print(catalog != null ? "ok" : "missing");
                Serial.print(", model status ");
                Serial.println(status.ordinal());
                Delay.millis(5000);
            }
        }
        new LogoFinder(display, MCU.getButtons(), MCU.getClock(), view, catalog, model).run();
    }

    private void run() throws IOException, InterruptedException, ExecutionException {
        while (true) {
            if (!showScene()) {
                Serial.println("scene image missing");
                Delay.millis(5000);
                continue;
            }
            caption("Press a button to find the logo");
            Serial.println("scene shown: press a button to search");
            waitForPress(-1);
            caption("Searching with JEV...");
            int found = findLogo();
            if (found >= 0) {
                view.inset(catalog, found, inset, MARK);
                caption("Found in " + millis(parallelMicros) + " ms. Press to reset");
            } else {
                caption("No logo found in " + millis(parallelMicros) + " ms. Press to reset");
            }
            waitForPress(found);
        }
    }

    private boolean showScene() throws IOException {
        try (InputStream scene = LogoFinder.class.getResourceAsStream("/ai/dm/logofinder/SCENE.565")) {
            return view.draw(scene);
        }
    }

    /** Times the search over the structured scope, reports it on serial, and returns the logo's icon index, or -1. */
    private int findLogo() throws InterruptedException, ExecutionException {
        int start = clock.micros();
        SearchResult parallelResult = new NoLogoFound();
        for (int run = 0; run < RUNS; run++) {
            parallelResult = search.parallel();
        }
        parallelMicros = (clock.micros() - start) / RUNS;
        int parallelMatches = search.matches();
        int parallelFound = switch (parallelResult) {
            case Found result -> result.icon();
            case NoLogoFound ignored -> -1;
        };

        Serial.print("icons: ");
        Serial.print(catalog.count());
        Serial.print(", grid ");
        Serial.print(catalog.grid());
        Serial.print("x");
        Serial.println(catalog.grid());
        report("structured scope", parallelFound, parallelMatches, parallelMicros);
        if (parallelFound >= 0) {
            Serial.print("logo at scene pixel ");
            Serial.print(catalog.centerX(parallelFound));
            Serial.print(",");
            Serial.println(catalog.centerY(parallelFound));
        } else {
            Serial.println("logo not found");
        }
        return parallelFound;
    }

    /** Microseconds as milliseconds with one decimal, such as 412.3. */
    private static String millis(int micros) {
        int tenths = (micros + 50) / 100;
        return (tenths / 10) + "." + (tenths % 10);
    }

    private static void report(String label, int found, int matches, int micros) {
        Serial.print(label);
        Serial.print(": icon ");
        Serial.print(found);
        Serial.print(" (");
        Serial.print(matches);
        Serial.print(" match), ");
        Serial.print(micros);
        Serial.println(" us per search");
    }

    /** Waits for a press of any button; while waiting, blinks the mark on icon {@code found} unless it is -1. */
    private void waitForPress(int found) {
        for (Button button : buttons) {
            button.wasPressed();
        }
        int elapsed = 0;
        boolean bright = false;
        while (true) {
            for (Button button : buttons) {
                if (button.wasPressed()) {
                    return;
                }
            }
            if (found >= 0 && elapsed % BLINK_MILLIS == 0) {
                bright = !bright;
                view.mark(catalog, catalog.centerX(found), catalog.centerY(found), bright ? MARK : MARK_DIM);
            }
            Delay.millis(POLL_MILLIS);
            elapsed += POLL_MILLIS;
        }
    }

    /** One line of text on a black band at the bottom of the panel. */
    private void caption(String text) {
        int height = 12;
        display.fillRect(0, display.height() - height, display.width(), height, 0);
        display.setTextSize(1);
        display.setTextColor(TEXT, 0);
        display.setCursor(4, display.height() - height + 2);
        display.print(text);
        display.flush();
    }
}
