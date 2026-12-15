package io.github.jabrena.juno.usecases.ai.dm.runner;

import io.github.jabrena.juno.usecases.ai.dm.runner.ai.RunnerFeatures;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
/**
 * The teacher the machine player learns from: for a frame of a real run it answers the least effort that still
 * survives. It plays scratch copies of the run ahead, through the same rules and the same obstacle sequence, and
 * keeps the button up whenever some later plan (wait, then hold for a while) still clears what is coming; only when
 * none does is pressing now the answer. So a tap is preferred to a hold, and a late jump to an early one.
 */
final class RunnerOracle {
    private static final int HORIZON = 40;
    private static final int MAX_WAIT = 20;
    private static final int WAIT_STEP = 2;
    private static final int[] HOLDS = {1, 2, 3, 4, 5, 6, 8, 10, 12, 16};

    private final RunnerModel probe;
    private final RunnerModel branch;

    RunnerOracle(int fieldWidth) {
        this.probe = new RunnerModel(fieldWidth);
        this.branch = new RunnerModel(fieldWidth);
    }

    /** The action for {@code model}'s current frame; {@code pressedBefore} is whether the button was down last frame. */
    int label(RunnerModel model, boolean pressedBefore) {
        return survives(model, pressedBefore, false) ? RunnerFeatures.RELEASE : RunnerFeatures.PRESS;
    }

    /** Plays one frame of {@code model} with the button {@code pressed}, after it was {@code pressedBefore}. */
    static void play(RunnerModel model, boolean pressedBefore, boolean pressed) {
        model.step(pressed && !pressedBefore, pressed);
    }

    private boolean survives(RunnerModel model, boolean pressedBefore, boolean pressNow) {
        probe.copyFrom(model);
        play(probe, pressedBefore, pressNow);
        if (!probe.isRunning()) {
            return false;
        }
        for (int wait = 0; wait <= MAX_WAIT; wait += WAIT_STEP) {
            for (int hold : HOLDS) {
                branch.copyFrom(probe);
                if (follows(branch, pressNow, wait, hold)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether waiting {@code wait} frames, then holding for {@code hold}, survives the horizon. */
    private static boolean follows(RunnerModel model, boolean pressedBefore, int wait, int hold) {
        boolean pressed = pressedBefore;
        for (int frame = 0; frame < HORIZON; frame++) {
            boolean press = frame >= wait && frame < wait + hold;
            play(model, pressed, press);
            pressed = press;
            if (!model.isRunning()) {
                return false;
            }
        }
        return true;
    }
}
