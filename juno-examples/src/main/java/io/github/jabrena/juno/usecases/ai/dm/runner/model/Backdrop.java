package io.github.jabrena.juno.usecases.ai.dm.runner.model;

/**
 * The scenery that scrolls behind the play: clouds that drift slower than the ground, the far ones slowest, so the
 * layers slide past each other in a parallax, and pebbles on the ground that move with it.
 *
 * @since 0.3.0
 */
public final class Backdrop {
    public static final int CLOUDS = 4;
    public static final int PEBBLES = 6;
    /** A near cloud's width in pixels; a far cloud is half as big. */
    public static final int CLOUD_WIDTH = 42;
    /** Per cloud: 1 for a far, half-size cloud, 2 for a near one; its row; its start; its speed in 1/16 of the ground's. */
    private static final int[] CLOUD_SCALE = {1, 2, 1, 2};
    private static final int[] CLOUD_Y = {20, 28, 46, 62};
    private static final int[] CLOUD_START = {30, 120, 210, 290};
    private static final int[] CLOUD_SPEED = {3, 6, 3, 6};

    private final int fieldWidth;
    /** Cloud positions in 1/16 pixels, so a slow cloud still moves a fraction of a pixel each frame. */
    private final int[] cloudX = new int[CLOUDS];
    private final int[] pebbleX = new int[PEBBLES];

    public Backdrop(int fieldWidth) {
        this.fieldWidth = fieldWidth;
    }

    public void reset() {
        for (int i = 0; i < CLOUDS; i++) {
            cloudX[i] = CLOUD_START[i] * 16;
        }
        int spacing = fieldWidth / PEBBLES;
        for (int i = 0; i < PEBBLES; i++) {
            pebbleX[i] = i * spacing + (i * 17) % spacing;
        }
    }

    /** Takes {@code other}'s cloud and pebble positions. */
    public void copyFrom(Backdrop other) {
        for (int i = 0; i < CLOUDS; i++) {
            cloudX[i] = other.cloudX[i];
        }
        for (int i = 0; i < PEBBLES; i++) {
            pebbleX[i] = other.pebbleX[i];
        }
    }

    /** Scrolls the ground {@code speed} pixels left and each cloud by its fraction of that; both wrap round. */
    public void scroll(int speed) {
        for (int i = 0; i < CLOUDS; i++) {
            cloudX[i] -= speed * CLOUD_SPEED[i];
            if (cloudX(i) + cloudWidth(i) <= 0) {
                cloudX[i] = (fieldWidth + (i * 23) % 40) * 16;
            }
        }
        for (int i = 0; i < PEBBLES; i++) {
            pebbleX[i] -= speed;
            if (pebbleX[i] < -6) {
                pebbleX[i] += fieldWidth + 6;
            }
        }
    }

    /** The cloud's left edge in pixels. */
    public int cloudX(int cloud) {
        return cloudX[cloud] >> 4;
    }

    public int cloudY(int cloud) {
        return CLOUD_Y[cloud];
    }

    /** 1 for a far, half-size cloud, 2 for a near one. */
    public int cloudScale(int cloud) {
        return CLOUD_SCALE[cloud];
    }

    public int cloudWidth(int cloud) {
        return CLOUD_WIDTH * CLOUD_SCALE[cloud] / 2;
    }

    public int pebbleX(int pebble) {
        return pebbleX[pebble];
    }
}
