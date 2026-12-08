package io.github.jabrena.juno.usecases.runner.model;

/**
 * The obstacles scrolling toward the robot: crates, stacked crates, stone pillars, and drones skimming the ground. A
 * fixed pool of slots is reused, so a run allocates nothing. The gap before the next obstacle grows with the speed, so
 * one jump can always clear what it has to.
 */
public final class Obstacles {
    public static final int SLOTS = 3;
    public static final int CRATE = 0;
    public static final int CRATE_PAIR = 1;
    public static final int PILLAR = 2;
    public static final int DRONE = 3;
    private static final int KINDS = 4;
    /** Frames the robot spends in a full jump: the gap scales with it so landings stay possible. */
    private static final int AIR_FRAMES = 32;

    private final int fieldWidth;
    private final int groundY;
    private final boolean[] active = new boolean[SLOTS];
    private final int[] x = new int[SLOTS];
    private final int[] kind = new int[SLOTS];
    private int nextGap;
    private int random = 0x2545F491;
    private int frame;

    public Obstacles(int fieldWidth, int groundY) {
        this.fieldWidth = fieldWidth;
        this.groundY = groundY;
    }

    public void reset() {
        for (int i = 0; i < SLOTS; i++) {
            active[i] = false;
        }
        nextGap = fieldWidth / 2;
        frame = 0;
    }

    /** Moves every obstacle {@code speed} pixels left and starts a new one once the gap behind the last is wide. */
    public void move(int speed) {
        frame++;
        int rightmost = Integer.MIN_VALUE;
        for (int i = 0; i < SLOTS; i++) {
            if (!active[i]) {
                continue;
            }
            x[i] -= speed;
            int right = x[i] + width(kind[i]);
            if (right < 0) {
                active[i] = false;
            } else if (right > rightmost) {
                rightmost = right;
            }
        }
        if (rightmost == Integer.MIN_VALUE || fieldWidth - rightmost >= nextGap) {
            spawn(speed);
        }
    }

    /** Whether any obstacle overlaps the box {@code left..right} x {@code top..bottom}. */
    public boolean hits(int left, int top, int right, int bottom) {
        for (int i = 0; i < SLOTS; i++) {
            if (active[i] && x[i] + 2 < right && x[i] + width(kind[i]) - 2 > left
                    && top(i) + 2 < bottom && top(i) + height(kind[i]) > top) {
                return true;
            }
        }
        return false;
    }

    public boolean isActive(int slot) {
        return active[slot];
    }

    public int x(int slot) {
        return x[slot];
    }

    public int kind(int slot) {
        return kind[slot];
    }

    /** The top edge: ground obstacles stand on the ground, a drone flies just above it. */
    public int top(int slot) {
        return topOf(kind[slot]);
    }

    /** The top edge of an obstacle of {@code kind}. */
    public int topOf(int kind) {
        return kind == DRONE ? groundY - 16 : groundY - height(kind);
    }

    /** Frames since the run started: a view spins the drones' rotors from it. */
    public int frame() {
        return frame;
    }

    public static int width(int kind) {
        return switch (kind) {
            case CRATE -> 16;
            case CRATE_PAIR -> 32;
            case PILLAR -> 12;
            default -> 22;
        };
    }

    public static int height(int kind) {
        return switch (kind) {
            case CRATE, CRATE_PAIR -> 16;
            case PILLAR -> 32;
            default -> 10;
        };
    }

    private void spawn(int speed) {
        for (int i = 0; i < SLOTS; i++) {
            if (!active[i]) {
                active[i] = true;
                x[i] = fieldWidth;
                kind[i] = next(KINDS);
                nextGap = speed * AIR_FRAMES + 30 + next(140);
                return;
            }
        }
    }

    /** A pseudo-random number in {@code 0..bound-1} from a xorshift generator: no allocation, no library. */
    private int next(int bound) {
        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        return (random >>> 1) % bound;
    }
}
