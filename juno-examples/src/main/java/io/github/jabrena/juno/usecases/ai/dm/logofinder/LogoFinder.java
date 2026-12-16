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
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoFinderModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.SearchResult;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.view.LogoFinderView;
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
    private static final int POLL_MILLIS = 20;
    private static final int BLINK_MILLIS = 400;

    private final Button[] buttons;
    private final LogoFinderModel model;
    private final LogoFinderView view;

    private LogoFinder(Button[] buttons, LogoFinderModel model, LogoFinderView view) {
        this.buttons = buttons;
        this.model = model;
        this.view = view;
    }

    public static void main(String[] args) throws IOException, InterruptedException, ExecutionException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Display display = MCU.getDisplay();
        IconCatalog catalog;
        //TODO Convert JPG -> Icons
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
        LogoFinderView view = new LogoFinderView(display, catalog);
        LogoFinderModel finderModel = new LogoFinderModel(catalog, model, MCU.getClock());
        new LogoFinder(MCU.getButtons(), finderModel, view).run();
    }

    private void run() throws IOException, InterruptedException, ExecutionException {
        while (true) {
            if (!view.showScene()) {
                Serial.println("scene image missing");
                Delay.millis(5000);
                continue;
            }
            view.caption("Press a button to find the logo");
            waitForPress(-1);
            view.caption("Searching with JEV...");
            SearchResult result = model.find();
            int found = LogoFinderModel.iconOf(result);
            view.showResult(found, model.micros());
            report(found, model.matches(result), model.micros());
            waitForPress(found);
        }
    }

    private static void report(int found, int matches, int micros) {
        Serial.print("search: icon ");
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
                view.mark(found, bright);
            }
            Delay.millis(POLL_MILLIS);
            elapsed += POLL_MILLIS;
        }
    }

}
