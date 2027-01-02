package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

import io.github.jabrena.juno.hardware.display.Display;

/**
 * The status line at the bottom of the panel, shared by both screens.
 *
 * @since 0.3.0
 */
public final class Footer {
    private static final int HEIGHT = 12;
    private static final int TEXT = Display.color(255, 255, 255);

    private final Display display;

    public Footer(Display display) {
        this.display = display;
    }

    public void show(String text) {
        display.fillRect(0, display.height() - HEIGHT, display.width(), HEIGHT, 0);
        display.setTextSize(1);
        display.setTextColor(TEXT, 0);
        display.setCursor(4, display.height() - HEIGHT + 2);
        display.print(text);
        display.flush();
    }
}
