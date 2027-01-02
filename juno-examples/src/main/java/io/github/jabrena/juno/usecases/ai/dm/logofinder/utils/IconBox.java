package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

/**
 * The bounding box of one connected icon, in scene pixels, with its foreground pixel count.
 *
 * @since 0.3.0
 */
public record IconBox(int left, int top, int right, int bottom, int area) {
    public int width() {
        return right - left + 1;
    }

    public int height() {
        return bottom - top + 1;
    }

    public int centerX() {
        return (left + right) / 2;
    }

    public int centerY() {
        return (top + bottom) / 2;
    }
}
