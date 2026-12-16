package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;

import java.io.IOException;
import java.io.InputStream;

/** The logo-finder view: renders the scene, search result and status captions. */
public final class LogoFinderView {
    private static final int MARK = Display.color(0, 255, 255);
    private static final int MARK_DIM = Display.color(0, 96, 96);
    private static final int TEXT = Display.color(255, 255, 255);

    private final Display display;
    private final SceneView scene;
    private final IconCatalog catalog;
    private final int[] inset;

    public LogoFinderView(Display display, IconCatalog catalog) {
        this.display = display;
        this.scene = new SceneView(display);
        this.catalog = catalog;
        this.inset = new int[catalog.grid() * catalog.grid()];
    }

    public boolean showScene() throws IOException {
        try (InputStream input = LogoFinderView.class.getResourceAsStream("/ai/dm/logofinder/SCENE.565")) {
            return scene.draw(input);
        }
    }

    public void showResult(int found, int micros) {
        if (found >= 0) {
            scene.inset(catalog, found, inset, MARK);
            caption("Found in " + millis(micros) + " ms. Press to reset");
        } else {
            caption("No logo found in " + millis(micros) + " ms. Press to reset");
        }
    }

    public void mark(int found, boolean bright) {
        scene.mark(catalog, catalog.centerX(found), catalog.centerY(found), bright ? MARK : MARK_DIM);
    }

    public void caption(String text) {
        int height = 12;
        display.fillRect(0, display.height() - height, display.width(), height, 0);
        display.setTextSize(1);
        display.setTextColor(TEXT, 0);
        display.setCursor(4, display.height() - height + 2);
        display.print(text);
        display.flush();
    }

    private static String millis(int micros) {
        int tenths = (micros + 50) / 100;
        return (tenths / 10) + "." + (tenths % 10);
    }
}
