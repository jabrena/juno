package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.hardware.display.Display;

/**
 * The player: a small robot that runs in place while the world scrolls past and jumps on a button press. Heights use
 * 1/16-pixel fixed point so the jump arc is smooth at 40 frames per second. The sprite paints every pixel of its box,
 * sky included, so moving it only has to clear the strip it left behind.
 */
final class Robot {
    private static final int X = 36;
    private static final int WIDTH = 18;
    private static final int HEIGHT = 24;
    private static final int JUMP_VELOCITY = -12 * 16;
    private static final int GRAVITY = 12;
    private static final int BODY = Display.color(90, 200, 230);
    private static final int VISOR = Display.color(20, 40, 60);
    private static final int EYE = Display.color(120, 255, 140);
    private static final int METAL = Display.color(60, 120, 150);

    /** The robot above its legs, 18 characters per row: {@code .} sky, {@code B} body, {@code V} visor, {@code E} eye, {@code M} metal. */
    private static final String TORSO =
            "........MM........"
            + "........MM........"
            + ".......EEEE......."
            + "........MM........"
            + "...BBBBBBBBBBBB..."
            + "..BBBBBBBBBBBBBB.."
            + "..BBVVVVVVVVVVBB.."
            + "..BBVVVVVVEEEVBB.."
            + "..BBVVVVVVEEEVBB.."
            + "..BBVVVVVVVVVVBB.."
            + "..BBBBBBBBBBBBBB.."
            + "...BBBBBBBBBBBB..."
            + "......MMMMMM......"
            + "..BBBBBBBBBBBBBB.."
            + ".BBBBBBBBBBBBBBBB."
            + ".BB.BBBBBBBBBB.BB."
            + ".MM.BBBBBBBBBB.MM."
            + "....BBBBBBBBBB...."
            + "....MMMMMMMMMM....";
    /** The legs, five rows each: two running strides and the tucked jump. */
    private static final String STRIDE_A =
            "....MMM....MMM...."
            + "...MMM......MMM..."
            + "...MM........MM..."
            + "..MMM........MMM.."
            + "..MMM........MMM..";
    private static final String STRIDE_B =
            "....MMM....MMM...."
            + ".....MMM..MMM....."
            + "......MM..MM......"
            + "......MMMMMMM....."
            + "......MMMMMMM.....";
    private static final String TUCKED =
            "....MMMMMMMMMM...."
            + ".....MMM..MMM....."
            + ".....MMM..MMM....."
            + ".................."
            + "..................";

    private final Display display;
    private final int groundY;
    /** Height of the feet above the ground, in 1/16 pixels; never negative. */
    private int lift;
    private int velocity;
    private int frame;
    private int drawnTop = -1;
    private String drawnLegs = TUCKED;
    private boolean crashed;

    Robot(Display display, int groundY) {
        this.display = display;
        this.groundY = groundY;
    }

    void reset() {
        lift = 0;
        velocity = 0;
        frame = 0;
        drawnTop = -1;
        crashed = false;
    }

    void jump() {
        if (lift == 0) {
            velocity = JUMP_VELOCITY;
        }
    }

    void move() {
        if (lift > 0 || velocity < 0) {
            lift -= velocity;
            velocity += GRAVITY;
            if (lift <= 0) {
                lift = 0;
                velocity = 0;
            }
        }
        frame++;
    }

    int left() {
        return X + 3;
    }

    int right() {
        return X + WIDTH - 3;
    }

    int top() {
        return bottom() - HEIGHT + 4;
    }

    int bottom() {
        return groundY - lift / 16;
    }

    /** Draws this frame's robot, repainting only when it moved or its legs changed. */
    void draw() {
        int top = bottom() - HEIGHT;
        String legs = lift > 0 ? TUCKED : (frame / 4) % 2 == 0 ? STRIDE_A : STRIDE_B;
        if (top == drawnTop && legs == drawnLegs) {
            return;
        }
        if (drawnTop >= 0 && top < drawnTop) {
            display.fillRect(X, top + HEIGHT, WIDTH, drawnTop - top, Scene.SKY);
        } else if (drawnTop >= 0 && top > drawnTop) {
            display.fillRect(X, drawnTop, WIDTH, top - drawnTop, Scene.SKY);
        }
        if (top != drawnTop) {
            drawRows(TORSO, top);
        }
        drawRows(legs, top + TORSO.length() / WIDTH);
        drawnTop = top;
        drawnLegs = legs;
    }

    /** Turns the eye and visor red where the robot stopped. */
    void drawCrashed() {
        if (!crashed) {
            crashed = true;
            int top = bottom() - HEIGHT;
            display.fillRect(X + 4, top + 6, WIDTH - 8, 4, Display.RED);
        }
    }

    /** Paints sprite rows as horizontal runs of one color each. */
    private void drawRows(String sprite, int y) {
        int rows = sprite.length() / WIDTH;
        for (int row = 0; row < rows; row++) {
            int offset = row * WIDTH;
            int start = 0;
            while (start < WIDTH) {
                char symbol = sprite.charAt(offset + start);
                int end = start + 1;
                while (end < WIDTH && sprite.charAt(offset + end) == symbol) {
                    end++;
                }
                display.fillRect(X + start, y + row, end - start, 1, colorOf(symbol));
                start = end;
            }
        }
    }

    private static int colorOf(char symbol) {
        return switch (symbol) {
            case 'B' -> BODY;
            case 'V' -> VISOR;
            case 'E' -> EYE;
            case 'M' -> METAL;
            default -> Scene.SKY;
        };
    }
}
