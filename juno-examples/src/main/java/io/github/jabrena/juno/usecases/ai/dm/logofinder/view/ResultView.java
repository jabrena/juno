package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.Found;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconExtractor;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoFinderModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.NoLogoFound;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.SearchResult;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.TimedSearch;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The second view: runs the search, then shows the icon the model picked, with an inset of its grid and a blinking
 * mark, and how long the search took. A press goes back to {@link LogoFinderViews#START}.
 *
 * @since 0.3.0
 */
public final class ResultView implements ButtonView {
    /** The mark changes brightness every 20 frames: 400 ms at 20 ms a frame. */
    private static final int BLINK_FRAMES = 20;
    private static final int MARK = Display.color(0, 255, 255);
    private static final int MARK_DIM = Display.color(0, 96, 96);

    private final Navigator navigator;
    private final TimedSearch search;
    private final SceneView scene;
    private final Footer footer;
    private final LogoFinderModel model;
    private final int[] inset = new int[IconExtractor.GRID * IconExtractor.GRID];
    private IconCatalog catalog;
    private SearchResult result = new NoLogoFound();
    private int frames;
    private boolean bright;

    public ResultView(Navigator navigator, LogoFinderModel model, TimedSearch search, SceneView scene, Footer footer) {
        this.navigator = navigator;
        this.model = model;
        this.search = search;
        this.scene = scene;
        this.footer = footer;
    }

    @Override
    public void enter() {
        frames = 0;
        bright = false;
        catalog = model.catalog();
        result = search.find();
        String time = millis(search.micros());
        if (result instanceof Found(int icon)) {
            scene.inset(catalog, icon, inset, MARK);
            footer.show("Found in " + time + " ms. Press to reset");
        } else {
            footer.show("No logo found in " + time + " ms. Press to reset");
        }
    }

    @Override
    public void render() {
        if (result instanceof Found(int icon) && frames % BLINK_FRAMES == 0) {
            bright = !bright;
            scene.mark(catalog, catalog.centerX(icon), catalog.centerY(icon), bright ? MARK : MARK_DIM);
        }
        frames++;
    }

    @Override
    public void pressed(int button) {
        navigator.show(LogoFinderViews.START);
    }

    private static String millis(int micros) {
        int tenths = (micros + 50) / 100;
        return (tenths / 10) + "." + (tenths % 10);
    }
}
