package io.github.jabrena.juno.usecases.ai.dm.runner;

import io.github.jabrena.juno.dm.JevModel;
import io.github.jabrena.juno.dm.QuantizedJevInference;
import io.github.jabrena.juno.dm.QuantizedJevModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.ai.RunnerFeatures;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;

/**
 * Trains the runner's JEV1 machine player from the {@link RunnerOracle}. Each round plays runs of the real game, labels
 * every frame with the oracle's answer, and counts, per one-hot feature, how often each action was right; a feature's
 * weight for an action is that action's share, so the model presses where the oracle mostly pressed. The first round
 * follows the oracle; the later ones follow the model trained so far, so it also learns to recover from the
 * situations its own mistakes lead to. Everything is deterministic: the obstacle sequence is the game's own.
 */
final class RunnerJevTraining {
    static final int FIELD_WIDTH = 320;
    private static final int ROUNDS = 4;
    private static final int FRAMES_PER_ROUND = 30_000;
    /** A run that gets this far starts over, so every speed is seen. */
    private static final int SCORE_CAP = 2_500;
    /** Without evidence the model keeps the button up. */
    private static final float RELEASE_BIAS = 0.01f;
    private static final int[] LEGAL = {RunnerFeatures.RELEASE, RunnerFeatures.PRESS};

    private RunnerJevTraining() {
    }

    static QuantizedJevModel train() {
        int[][] counts = new int[RunnerFeatures.ACTIONS][RunnerFeatures.COUNT];
        RunnerOracle oracle = new RunnerOracle(FIELD_WIDTH);
        QuantizedJevModel model = null;
        for (int round = 0; round < ROUNDS; round++) {
            collect(oracle, model, counts);
            model = build(counts);
        }
        return model;
    }

    /** The mean score of {@code runs} runs played by {@code model}, each stopped at {@code frameCap} frames. */
    static int meanScore(QuantizedJevModel model, int runs, int frameCap) {
        RunnerModel game = new RunnerModel(FIELD_WIDTH);
        MachinePolicy policy = new MachinePolicy(model);
        int total = 0;
        for (int run = 0; run < runs; run++) {
            game.start();
            boolean pressed = false;
            for (int frame = 0; frame < frameCap && game.isRunning(); frame++) {
                boolean press = policy.press(game);
                RunnerOracle.play(game, pressed, press);
                pressed = press;
            }
            total += game.score();
        }
        return total / runs;
    }

    private static void collect(RunnerOracle oracle, QuantizedJevModel model, int[][] counts) {
        RunnerModel game = new RunnerModel(FIELD_WIDTH);
        MachinePolicy policy = model == null ? null : new MachinePolicy(model);
        game.start();
        boolean pressed = false;
        for (int frame = 0; frame < FRAMES_PER_ROUND; frame++) {
            if (!game.isRunning() || game.score() >= SCORE_CAP) {
                game.start();
                pressed = false;
            }
            int label = oracle.label(game, pressed);
            counts[label][RunnerFeatures.index(game)]++;
            boolean press = policy == null ? label == RunnerFeatures.PRESS : policy.press(game);
            RunnerOracle.play(game, pressed, press);
            pressed = press;
        }
    }

    private static QuantizedJevModel build(int[][] counts) {
        float[][] weights = new float[RunnerFeatures.ACTIONS][RunnerFeatures.COUNT];
        for (int feature = 0; feature < RunnerFeatures.COUNT; feature++) {
            int seen = counts[RunnerFeatures.RELEASE][feature] + counts[RunnerFeatures.PRESS][feature];
            if (seen == 0) {
                continue;
            }
            for (int action = 0; action < RunnerFeatures.ACTIONS; action++) {
                weights[action][feature] = counts[action][feature] / (float) seen;
            }
        }
        return QuantizedJevModel.from(new JevModel(weights, new float[] {RELEASE_BIAS, 0f}));
    }

    /** A quantized model playing the game, through the same one-hot features the board encodes. */
    static final class MachinePolicy {
        private final QuantizedJevInference inference;
        private final float[] features = new float[RunnerFeatures.COUNT];
        private int set = -1;

        MachinePolicy(QuantizedJevModel model) {
            this.inference = new QuantizedJevInference(model);
        }

        boolean press(RunnerModel game) {
            if (set >= 0) {
                features[set] = 0f;
            }
            set = RunnerFeatures.index(game);
            features[set] = 1f;
            return inference.evaluate(features, LEGAL, LEGAL.length) == RunnerFeatures.PRESS;
        }
    }
}
