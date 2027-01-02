package io.github.jabrena.juno.usecases.ai.dm.runner.model;

/**
 * The player: a robot that runs in place while the world scrolls past, and jumps. The longer the button is held, the
 * higher the jump: releasing it while the robot still rises fast cuts the climb short, so a tap hops over a crate and
 * a long press clears a pillar. Heights use 1/16-pixel fixed point so the arc is smooth at 40 frames per second.
 *
 * @since 0.3.0
 */
public final class Robot {
    /** The sprite's left edge and size, in pixels: the box a view paints. */
    public static final int X = 36;
    public static final int WIDTH = 18;
    public static final int HEIGHT = 24;
    private static final int JUMP_VELOCITY = -12 * 16;
    /** The fastest climb left once the button is released: a tap peaks about 25 pixels up, a full press about 100. */
    private static final int RELEASED_VELOCITY = -4 * 16;
    private static final int GRAVITY = 12;

    private final int groundY;
    /** Height of the feet above the ground, in 1/16 pixels; never negative. */
    private int lift;
    private int velocity;
    private int frame;

    public Robot(int groundY) {
        this.groundY = groundY;
    }

    public void reset() {
        lift = 0;
        velocity = 0;
        frame = 0;
    }

    /** Takes off, if the robot stands on the ground. */
    public void jump() {
        if (lift == 0) {
            velocity = JUMP_VELOCITY;
        }
    }

    /**
     * Advances the jump one frame; {@code held} is whether the jump button is still down. The take-off frame always climbs
     * at full speed, so even a press shorter than a frame gives a short hop.
     */
    public void move(boolean held) {
        if (lift > 0 || velocity < 0) {
            lift -= velocity;
            velocity += GRAVITY;
            if (!held && velocity < RELEASED_VELOCITY) {
                velocity = RELEASED_VELOCITY;
            }
            if (lift <= 0) {
                lift = 0;
                velocity = 0;
            }
        }
        frame++;
    }

    /** Takes {@code other}'s jump, so a copy can play ahead without touching the original. */
    public void copyFrom(Robot other) {
        lift = other.lift;
        velocity = other.velocity;
        frame = other.frame;
    }

    /** Whether the robot is still climbing. */
    public boolean isRising() {
        return velocity < 0;
    }

    public boolean isAirborne() {
        return lift > 0;
    }

    /** Frames since the run started: a view picks the running stride from it. */
    public int frame() {
        return frame;
    }

    /** How high the feet are above the ground, in whole pixels. */
    public int altitude() {
        return lift / 16;
    }

    /** The feet's y coordinate: the sprite's bottom edge. */
    public int bottom() {
        return groundY - lift / 16;
    }

    /** The sprite's top edge. */
    public int spriteTop() {
        return bottom() - HEIGHT;
    }

    /** The collision box, a little inside the sprite so a graze does not count. */
    public int hitLeft() {
        return X + 3;
    }

    public int hitRight() {
        return X + WIDTH - 3;
    }

    public int hitTop() {
        return bottom() - HEIGHT + 4;
    }
}
