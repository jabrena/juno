package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;

import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Obstacles;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * Draws the model's obstacles, clearing the strip each one left behind since the previous frame.
 *
 * @since 0.3.0
 */
public final class ObstacleSprites {
    private static final int WOOD = Display.color(170, 100, 40);
    private static final int WOOD_DARK = Display.color(110, 60, 20);
    private static final int STONE = Display.color(150, 150, 160);
    private static final int STONE_DARK = Display.color(90, 90, 105);
    private static final int DRONE_BODY = Display.color(230, 70, 90);
    private static final int ROTOR = Display.color(230, 230, 230);
    private static final int NOT_DRAWN = Integer.MIN_VALUE;

    private final Display display;
    private final Palette palette;
    private final Obstacles obstacles;
    private final int[] drawnX = new int[Obstacles.SLOTS];
    private final int[] drawnKind = new int[Obstacles.SLOTS];

    public ObstacleSprites(Display display, RunnerModel model, Palette palette) {
        this.display = display;
        this.palette = palette;
        this.obstacles = model.obstacles();
    }

    /** Forgets what was drawn: the screen was repainted. */
    public void reset() {
        for (int i = 0; i < Obstacles.SLOTS; i++) {
            drawnX[i] = NOT_DRAWN;
        }
    }

    public void update() {
        for (int i = 0; i < Obstacles.SLOTS; i++) {
            boolean active = obstacles.isActive(i);
            // An obstacle that left the screen, or whose slot was reused at the right edge, is gone from the model
            // before its last columns at the left edge were cleared: clear where it was last drawn.
            if (drawnX[i] != NOT_DRAWN && (!active || obstacles.x(i) > drawnX[i])) {
                int kind = drawnKind[i];
                display.fillRect(drawnX[i], obstacles.topOf(kind), Obstacles.width(kind), Obstacles.height(kind),
                        palette.sky());
                drawnX[i] = NOT_DRAWN;
            }
            if (!active) {
                continue;
            }
            int x = obstacles.x(i);
            int kind = obstacles.kind(i);
            draw(i, x, kind);
            // A slot reused for a new obstacle starts at the right edge, so only a move to the left leaves a strip.
            if (drawnX[i] != NOT_DRAWN && drawnX[i] > x) {
                display.fillRect(x + Obstacles.width(kind), obstacles.top(i), drawnX[i] - x, Obstacles.height(kind),
                        palette.sky());
            }
            drawnX[i] = x;
            drawnKind[i] = kind;
        }
    }

    private void draw(int slot, int left, int kind) {
        int top = obstacles.top(slot);
        switch (kind) {
            case Obstacles.CRATE -> drawCrate(left, top);
            case Obstacles.CRATE_PAIR, Obstacles.CRATE_ROW -> {
                for (int x = 0; x < Obstacles.width(kind); x += 16) {
                    drawCrate(left + x, top);
                }
            }
            case Obstacles.PILLAR, Obstacles.TALL_PILLAR -> drawPillar(left, top, Obstacles.height(kind));
            default -> {
                display.fillRect(left, top + 3, 22, 7, DRONE_BODY);
                display.fillRect(left + 4, top + 5, 4, 3, ROTOR);
                boolean spin = (obstacles.frame() / 2) % 2 == 0;
                display.fillRect(left, top, 22, 2, palette.sky());
                display.fillRect(left + (spin ? 0 : 4), top, 8, 2, ROTOR);
                display.fillRect(left + (spin ? 14 : 10), top, 8, 2, ROTOR);
            }
        }
    }

    private void drawPillar(int left, int top, int height) {
        display.fillRect(left, top, 12, height, STONE);
        display.fillRect(left + 3, top + 4, 2, height - 8, STONE_DARK);
        display.fillRect(left + 8, top + 4, 2, height - 8, STONE_DARK);
        display.fillRect(left, top, 12, 3, STONE_DARK);
    }

    private void drawCrate(int left, int top) {
        display.fillRect(left, top, 16, 16, WOOD_DARK);
        display.fillRect(left + 2, top + 2, 12, 12, WOOD);
        display.fillRect(left + 7, top + 2, 2, 12, WOOD_DARK);
    }
}
