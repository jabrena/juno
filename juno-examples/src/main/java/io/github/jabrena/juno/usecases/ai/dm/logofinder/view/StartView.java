package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.ai.ModelStatus;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoFinderModel;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The scene view: the scene and a prompt. The first time it is shown it loads the JDM1 model; while the icons are still
 * being extracted on their virtual thread, the footer shows how far that has got, and presses wait. Once the icons are
 * ready, a press shows {@link LogoFinderViews#RESULT}, which runs the search.
 *
 * @since 0.3.0
 */
public final class StartView implements ButtonView {
    private static final int NOT_SHOWN = -1;

    private final Navigator navigator;
    private final LogoFinderModel model;
    private final SceneView scene;
    private final Footer footer;
    private boolean modelLoaded;
    private boolean failed;
    private String prompt;
    private int shownProgress = NOT_SHOWN;

    public StartView(Navigator navigator, LogoFinderModel model, SceneView scene, Footer footer) {
        this.navigator = navigator;
        this.model = model;
        this.scene = scene;
        this.footer = footer;
    }

    @Override
    public void enter() {
        scene.draw();
        if (!modelLoaded && !loadModel()) {
            failed = true;
            return;
        }
        if (prompt != null) {
            footer.show(prompt);
        } else {
            shownProgress = NOT_SHOWN;
            render();
        }
    }

    @Override
    public void render() {
        if (failed || prompt != null) {
            return;
        }
        if (model.extractionFailed()) {
            failed = true;
            footer.show("Too many shapes in the scene");
        } else if (model.ready()) {
            prompt = model.catalog().count() + " icons in " + model.extractionMillis() + " ms. Press to search";
            footer.show(prompt);
        } else if (model.progress() != shownProgress) {
            shownProgress = model.progress();
            footer.show("Extracting icons from the scene... " + shownProgress + "%");
        }
    }

    @Override
    public void pressed(int button) {
        if (failed || prompt == null) {
            return;
        }
        footer.show("Searching with JDM1...");
        navigator.show(LogoFinderViews.RESULT);
    }

    /** Loads the JDM1 model, showing it on the footer; leaves the failure there. */
    private boolean loadModel() {
        footer.show("Loading JDM1 model...");
        // The build links LOGO.JDM1 and rejects an invalid one, so begin() fails only when PSRAM has no room for it.
        ModelStatus status = model.loadModel();
        if (status != ModelStatus.OK) {
            footer.show("Model not loaded: status " + status.ordinal());
            return false;
        }
        modelLoaded = true;
        return true;
    }
}
