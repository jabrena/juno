package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Robot;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * Draws the model's robot. The sprite paints every pixel of its box, sky included, so moving it only has to clear the
 * strip it left behind.
 *
 * @since 0.3.0
 */
public final class RobotSprite {
    private static final int X = Robot.X;
    private static final int WIDTH = Robot.WIDTH;
    private static final int HEIGHT = Robot.HEIGHT;
    private static final int VISOR = Display.color(20, 40, 60);
    private static final int EYE = Display.color(120, 255, 140);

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
    private final Palette palette;
    private final Robot robot;
    private int drawnTop = -1;
    private String drawnLegs = TUCKED;

    public RobotSprite(Display display, RunnerModel model, Palette palette) {
        this.display = display;
        this.palette = palette;
        this.robot = model.robot();
    }

    /** Forgets what was drawn: the screen was repainted. */
    public void reset() {
        drawnTop = -1;
    }

    /** Draws this frame's robot, repainting only when it moved or its legs changed. */
    public void draw() {
        int top = robot.spriteTop();
        String legs = robot.isAirborne() ? TUCKED : (robot.frame() / 4) % 2 == 0 ? STRIDE_A : STRIDE_B;
        if (top == drawnTop && legs == drawnLegs) {
            return;
        }
        if (drawnTop >= 0 && top < drawnTop) {
            display.fillRect(X, top + HEIGHT, WIDTH, drawnTop - top, palette.sky());
        } else if (drawnTop >= 0 && top > drawnTop) {
            display.fillRect(X, drawnTop, WIDTH, top - drawnTop, palette.sky());
        }
        if (top != drawnTop) {
            drawRows(TORSO, top);
        }
        drawRows(legs, top + TORSO.length() / WIDTH);
        drawnTop = top;
        drawnLegs = legs;
    }

    /** Turns the eye and visor red where the robot stopped. */
    public void drawCrashed() {
        display.fillRect(X + 4, robot.spriteTop() + 6, WIDTH - 8, 4, Display.RED);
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

    private int colorOf(char symbol) {
        return switch (symbol) {
            case 'B' -> palette.robotBody();
            case 'V' -> VISOR;
            case 'E' -> EYE;
            case 'M' -> palette.robotMetal();
            default -> palette.sky();
        };
    }
}
