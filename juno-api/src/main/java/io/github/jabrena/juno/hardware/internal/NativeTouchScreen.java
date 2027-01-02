package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;

/**
 * The CoreP4X's capacitive touch panel, implemented by compiler intrinsics over M5Unified's display.
 *
 * @since 0.3.0
 */
public final class NativeTouchScreen implements MultiTouchScreen {
    private static final NativeTouchScreen INSTANCE = new NativeTouchScreen();
    private static MultiTouchScreen touchScreen = INSTANCE;

    private int count;
    private int lastX;
    private int lastY;

    private NativeTouchScreen() {
    }

    /** The touch panel the MCU facade hands out. */
    public static MultiTouchScreen touchScreen() {
        return touchScreen;
    }

    /** Replaces the panel for a whole-program emulator or unit test, never on the board. */
    public static void setTouchScreen(MultiTouchScreen replacement) {
        touchScreen = replacement;
    }

    @Override
    public boolean readTouch() {
        count = sample();
        if (count == 0) {
            return false;
        }
        lastX = pointX(0);
        lastY = pointY(0);
        return true;
    }

    @Override
    public int touchX() {
        return lastX;
    }

    @Override
    public int touchY() {
        return lastY;
    }

    @Override
    public int touchCount() {
        return count;
    }

    @Override
    public int touchX(int index) {
        return index < 0 || index >= count ? -1 : pointX(index);
    }

    @Override
    public int touchY(int index) {
        return index < 0 || index >= count ? -1 : pointY(index);
    }

    /** Reads every finger on the panel into the runtime's buffer and returns how many there are. */
    private static native int sample();

    private static native int pointX(int index);

    private static native int pointY(int index);
}
