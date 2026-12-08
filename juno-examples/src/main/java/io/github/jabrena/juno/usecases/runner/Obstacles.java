package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.hardware.display.Display;

/**
 * The obstacles scrolling toward the robot: crates, stacked crates, stone pillars, and drones skimming the ground. A
 * fixed pool of slots is reused, so a run allocates nothing. The gap before the next obstacle grows with the speed, so
 * one jump can always clear what it has to.
 */
final class Obstacles {
    private static final int SLOTS = 3;
    private static final int CRATE = 0;
    private static final int CRATE_PAIR = 1;
    private static final int PILLAR = 2;
    private static final int DRONE = 3;
    private static final int KINDS = 4;
    /** Frames the robot spends in the air: the gap scales with it so landings stay possible. */
    private static final int AIR_FRAMES = 32;
    private static final int WOOD = Display.color(170, 100, 40);
    private static final int WOOD_DARK = Display.color(110, 60, 20);
    private static final int STONE = Display.color(150, 150, 160);
    private static final int STONE_DARK = Display.color(90, 90, 105);
    private static final int DRONE_BODY = Display.color(230, 70, 90);
    private static final int ROTOR = Display.color(230, 230, 230);

    private final Display display;
    private final int groundY;
    private final boolean[] active = new boolean[SLOTS];
    private final int[] x = new int[SLOTS];
    private final int[] kind = new int[SLOTS];
    private int nextGap;
    private int random = 0x2545F491;
    private int frame;

    Obstacles(Display display, int groundY) {
        this.display = display;
        this.groundY = groundY;
    }

    void reset() {
        for (int i = 0; i < SLOTS; i++) {
            active[i] = false;
        }
        nextGap = display.width() / 2;
        frame = 0;
    }

    /** Moves every obstacle {@code speed} pixels left and starts a new one once the gap behind the last is wide. */
    void move(int speed) {
        frame++;
        int rightmost = Integer.MIN_VALUE;
        for (int i = 0; i < SLOTS; i++) {
            if (!active[i]) {
                continue;
            }
            x[i] -= speed;
            draw(i);
            display.fillRect(x[i] + width(kind[i]), top(kind[i]), speed, height(kind[i]), Scene.SKY);
            if (x[i] + width(kind[i]) < 0) {
                active[i] = false;
            } else if (x[i] + width(kind[i]) > rightmost) {
                rightmost = x[i] + width(kind[i]);
            }
        }
        if (rightmost == Integer.MIN_VALUE || display.width() - rightmost >= nextGap) {
            spawn(speed);
        }
    }

    /** Whether any obstacle overlaps the box {@code left..right} x {@code top..bottom}. */
    boolean hits(int left, int top, int right, int bottom) {
        for (int i = 0; i < SLOTS; i++) {
            if (active[i] && x[i] + 2 < right && x[i] + width(kind[i]) - 2 > left
                    && top(kind[i]) + 2 < bottom && top(kind[i]) + height(kind[i]) > top) {
                return true;
            }
        }
        return false;
    }

    private void spawn(int speed) {
        for (int i = 0; i < SLOTS; i++) {
            if (!active[i]) {
                active[i] = true;
                x[i] = display.width();
                kind[i] = next(KINDS);
                nextGap = speed * AIR_FRAMES + 30 + next(140);
                return;
            }
        }
    }

    private void draw(int i) {
        int left = x[i];
        int top = top(kind[i]);
        switch (kind[i]) {
            case CRATE -> drawCrate(left, top);
            case CRATE_PAIR -> {
                drawCrate(left, top);
                drawCrate(left + 16, top);
            }
            case PILLAR -> {
                display.fillRect(left, top, 12, 32, STONE);
                display.fillRect(left + 3, top + 4, 2, 24, STONE_DARK);
                display.fillRect(left + 8, top + 4, 2, 24, STONE_DARK);
                display.fillRect(left, top, 12, 3, STONE_DARK);
            }
            default -> {
                display.fillRect(left, top + 3, 22, 7, DRONE_BODY);
                display.fillRect(left + 4, top + 5, 4, 3, ROTOR);
                boolean spin = (frame / 2) % 2 == 0;
                display.fillRect(left, top, 22, 2, Scene.SKY);
                display.fillRect(left + (spin ? 0 : 4), top, 8, 2, ROTOR);
                display.fillRect(left + (spin ? 14 : 10), top, 8, 2, ROTOR);
            }
        }
    }

    private void drawCrate(int left, int top) {
        display.fillRect(left, top, 16, 16, WOOD_DARK);
        display.fillRect(left + 2, top + 2, 12, 12, WOOD);
        display.fillRect(left + 7, top + 2, 2, 12, WOOD_DARK);
    }

    private static int width(int kind) {
        return switch (kind) {
            case CRATE -> 16;
            case CRATE_PAIR -> 32;
            case PILLAR -> 12;
            default -> 22;
        };
    }

    private static int height(int kind) {
        return switch (kind) {
            case CRATE, CRATE_PAIR -> 16;
            case PILLAR -> 32;
            default -> 10;
        };
    }

    /** The top edge: ground obstacles stand on the ground, a drone flies just above it. */
    private int top(int kind) {
        return kind == DRONE ? groundY - 16 : groundY - height(kind);
    }

    /** A pseudo-random number in {@code 0..bound-1} from a xorshift generator: no allocation, no library. */
    private int next(int bound) {
        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        return (random >>> 1) % bound;
    }
}
