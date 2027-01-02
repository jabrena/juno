package io.github.jabrena.juno.usecases.supabase.dashboard.intro;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.image.ArduinoUnoBoardImage;
import io.github.jabrena.juno.util.image.Drawable;
import io.github.jabrena.juno.util.image.JavaLogoImage;
import io.github.jabrena.juno.util.mvc.Navigator;
import io.github.jabrena.juno.util.mvc.View;

/**
 * Dashboard-owned startup intro: Java, then Arduino, before handing control to the gathering view.
 *
 * @since 0.1.0
 */
public final class IntroView implements View {

    private final TftTouchShield tft;
    private static final Clock CLOCK = MCU.getClock();
    /** How long each image stays on screen after it has been drawn, so slow drawing does not eat into it. */
    static final int STEP_MILLIS = 3000;
    static final int NONE = -1;
    static final int LOGO = 0;
    static final int BOARD = 1;

    private final Navigator navigator;
    private final int nextViewId;
    private final Drawable javaLogo;
    private final Drawable arduinoBoard;
    private int shownStep;
    private int shownAt;

    public IntroView(TftTouchShield tft, Navigator navigator, int nextViewId) {
        this.tft = tft;
        this.navigator = navigator;
        this.nextViewId = nextViewId;
        javaLogo = new JavaLogoImage(tft);
        arduinoBoard = new ArduinoUnoBoardImage(tft);
    }

    @Override
    public void enter() {
        shownStep = NONE;
    }

    @Override
    public void render() {
        if (shownStep != NONE && CLOCK.millis() - shownAt < STEP_MILLIS) {
            return;
        }
        if (shownStep == BOARD) {
            navigator.show(nextViewId);
            return;
        }
        shownStep = shownStep + 1;
        tft.fillScreen(TftTouchShield.WHITE);
        if (shownStep == LOGO) {
            javaLogo.draw();
        } else {
            arduinoBoard.draw();
        }
        shownAt = CLOCK.millis();
    }

    @Override
    public void touch(int x, int y) {
    }
}
