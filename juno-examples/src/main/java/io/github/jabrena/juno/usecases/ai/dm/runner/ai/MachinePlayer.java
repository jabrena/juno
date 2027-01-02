package io.github.jabrena.juno.usecases.ai.dm.runner.ai;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.ai.ModelStatus;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * The machine player: the board's JDM1 engine running {@code RUNNER.JDM1}, which the build links with
 * {@code -Djuno.dm.model}. Each frame it encodes the run with {@link RunnerFeatures}, exactly as the training did, and
 * the model answers whether the button is down. The buffers are allocated once, so deciding allocates nothing.
 *
 * @since 0.3.0
 */
public final class MachinePlayer {
    private final DecisionModel engine;
    private final RunnerFeatures features = new RunnerFeatures();
    private final int[] legalActions = {RunnerFeatures.RELEASE, RunnerFeatures.PRESS};
    private boolean ready;

    public MachinePlayer(DecisionModel engine) {
        this.engine = engine;
    }

    /** Loads the linked model; the machine can play only when it has the runner's actions and features. */
    public boolean begin() {
        ready = engine.begin() == ModelStatus.OK && engine.actions() == RunnerFeatures.ACTIONS
                && engine.features() == RunnerFeatures.COUNT;
        return ready;
    }

    public boolean isReady() {
        return ready;
    }

    /** Whether the machine holds the button down in {@code model}'s current frame. */
    public boolean presses(RunnerModel model) {
        return engine.evaluate(features.encode(model), legalActions) == RunnerFeatures.PRESS;
    }
}
