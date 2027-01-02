package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * The second opening view: the Java logo centered on a panel filled with the logo's own background, for
 * {@value #SHOW_FRAMES} frames (3 s), then {@link LogoFinderViews#START}. A press goes on at once.
 *
 * @since 0.3.0
 */
public final class JavaLogo implements ButtonView {
    /** 3 s at 20 ms a frame. */
    private static final int SHOW_FRAMES = 150;

    private final Navigator navigator;
    private final Display display;
    private final JavaLogoImage logo;
    private int frames;

    public JavaLogo(Navigator navigator, Display display) {
        this.navigator = navigator;
        this.display = display;
        this.logo = new JavaLogoImage(display, (display.width() - JavaLogoImage.WIDTH) / 2,
                (display.height() - JavaLogoImage.HEIGHT) / 2);
    }

    @Override
    public void enter() {
        frames = 0;
        display.fillScreen(JavaLogoImage.BACKGROUND);
        logo.draw();
    }

    @Override
    public void render() {
        frames++;
        if (frames == SHOW_FRAMES) {
            navigator.show(LogoFinderViews.START);
        }
    }

    @Override
    public void pressed(int button) {
        navigator.show(LogoFinderViews.START);
    }
}
