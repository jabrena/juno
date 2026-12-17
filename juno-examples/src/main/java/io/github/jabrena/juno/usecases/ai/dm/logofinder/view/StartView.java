package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

import java.io.IOException;
import java.io.InputStream;

/** The first view: the bare scene and a prompt. A press shows {@link LogoFinderViews#RESULT}, which runs the search. */
public final class StartView implements ButtonView {
    /** The panel-sized scene, linked from the tracked resources. */
    private static final String SCENE_RESOURCE = "/ai/dm/logofinder/SCENE.565";

    private final Navigator navigator;
    private final SceneView scene;
    private final Footer footer;
    private boolean ready;

    public StartView(Navigator navigator, SceneView scene, Footer footer) {
        this.navigator = navigator;
        this.scene = scene;
        this.footer = footer;
    }

    @Override
    public void enter() {
        ready = drawScene();
        if (ready) {
            footer.show("Press a button to find the logo");
        } else {
            Serial.println("scene image missing");
            footer.show("Scene image missing");
        }
    }

    @Override
    public void render() {
        // A still screen until a button is pressed.
    }

    @Override
    public void pressed(int button) {
        if (!ready) {
            return;
        }
        footer.show("Searching with JEV...");
        navigator.show(LogoFinderViews.RESULT);
    }

    private boolean drawScene() {
        try (InputStream input = StartView.class.getResourceAsStream(SCENE_RESOURCE)) {
            return scene.draw(input);
        } catch (IOException unreadable) {
            return false;
        }
    }
}
