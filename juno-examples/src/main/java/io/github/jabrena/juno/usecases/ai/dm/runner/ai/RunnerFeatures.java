package io.github.jabrena.juno.usecases.ai.dm.runner.ai;

import io.github.jabrena.juno.usecases.ai.dm.runner.model.Obstacles;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Robot;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * What the decision model sees of a run, as a one-hot feature vector: the robot's phase (on the ground, rising in one
 * of thirteen 8-pixel height bands, or falling) crossed with the kind of the next obstacle it has not passed yet (or
 * none in sight) and a count of frames at the current speed: on the ground, until that obstacle reaches the robot;
 * climbing, until its far edge has passed. Exactly one of the {@link #COUNT} features is 1. The same encoder builds
 * the training examples on the build machine and the state the board evaluates, so the two can never drift apart. The
 * buffer is allocated once and reused, so encoding allocates nothing. Knowing how high it already climbed is what lets
 * the model let go early for a crate and hold on for a tall pillar.
 *
 * @since 0.3.0
 */
public final class RunnerFeatures {
    /** The model's actions: keep the button up, or hold it down this frame. */
    public static final int RELEASE = 0;
    public static final int PRESS = 1;
    public static final int ACTIONS = 2;
    private static final int GROUND = 0;
    /** Rising phases follow the ground one, a band of {@code BAND} pixels each; the top band takes everything above. */
    private static final int RISING_BANDS = 13;
    private static final int BAND = 8;
    private static final int FALLING = 1 + RISING_BANDS;
    private static final int PHASES = FALLING + 1;
    /** The obstacle kinds, then "nothing ahead". */
    private static final int KINDS = Obstacles.KINDS + 1;
    private static final int NOTHING_AHEAD = Obstacles.KINDS;
    /** Frames to impact, 0 to {@code HORIZON - 1}; further away counts as the last one. */
    private static final int HORIZON = 24;
    public static final int COUNT = PHASES * KINDS * HORIZON;

    private final int[] state = new int[COUNT];
    private int set = -1;

    /** Fills the vector for {@code model}'s current frame and returns it; the array is this encoder's own. */
    public int[] encode(RunnerModel model) {
        if (set >= 0) {
            state[set] = 0;
        }
        set = index(model);
        state[set] = 1;
        return state;
    }

    /** The index of the one feature that is set for {@code model}'s current frame. */
    public static int index(RunnerModel model) {
        Robot robot = model.robot();
        int phase = FALLING;
        if (robot.isRising()) {
            phase = 1 + Math.min(robot.altitude() / BAND, RISING_BANDS - 1);
        } else if (!robot.isAirborne()) {
            phase = GROUND;
        }
        Obstacles obstacles = model.obstacles();
        int next = -1;
        for (int slot = 0; slot < Obstacles.SLOTS; slot++) {
            boolean ahead = obstacles.isActive(slot)
                    && obstacles.x(slot) + Obstacles.width(obstacles.kind(slot)) - 2 > robot.hitLeft();
            if (ahead && (next < 0 || obstacles.x(slot) < obstacles.x(next))) {
                next = slot;
            }
        }
        int kind = NOTHING_AHEAD;
        int frames = HORIZON - 1;
        if (next >= 0) {
            kind = obstacles.kind(next);
            // On the ground the question is when to take off: frames until the near edge arrives. Climbing, it is
            // how long to stay up: frames until the far edge has passed, which grows with the width and the slowness.
            int gap = robot.isRising()
                    ? obstacles.x(next) + Obstacles.width(kind) - 2 - robot.hitLeft()
                    : obstacles.x(next) + 2 - robot.hitRight();
            int speed = model.speed() > 0 ? model.speed() : 1;
            frames = gap <= 0 ? 0 : gap / speed;
            if (frames > HORIZON - 1) {
                frames = HORIZON - 1;
            }
        }
        return (phase * KINDS + kind) * HORIZON + frames;
    }
}
