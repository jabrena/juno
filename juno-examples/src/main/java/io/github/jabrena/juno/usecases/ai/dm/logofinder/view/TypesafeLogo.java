package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The opening view: the Typesafe logo, the one hidden in the scene, on a panel filled with the logo's own background.
 * A press, or {@value #SHOW_FRAMES} frames without one, goes on to {@link LogoFinderViews#JAVA}.
 *
 * @since 0.3.0
 */
public final class TypesafeLogo implements ButtonView {
    /** 5 s at 20 ms a frame. */
    private static final int SHOW_FRAMES = 250;

    private final Navigator navigator;
    private final Display display;
    private final Footer footer;
    private final TypesafeLogoImage logo;
    private int frames;

    public TypesafeLogo(Navigator navigator, Display display, Footer footer) {
        this.navigator = navigator;
        this.display = display;
        this.footer = footer;
        this.logo = new TypesafeLogoImage(display, (display.width() - TypesafeLogoImage.WIDTH) / 2, 4);
    }

    @Override
    public void enter() {
        frames = 0;
        display.fillScreen(TypesafeLogoImage.BACKGROUND);
        logo.draw();
        footer.show("Jev ...................... Intelligence beyond chat");
    }

    @Override
    public void render() {
        frames++;
        if (frames == SHOW_FRAMES) {
            navigator.show(LogoFinderViews.JAVA);
        }
    }

    @Override
    public void pressed(int button) {
        navigator.show(LogoFinderViews.JAVA);
    }
}
