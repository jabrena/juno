package io.github.jabrena.juno.dm;

import java.util.List;

/**
 * Deterministic perceptron trainer for the first JDM1 decision-model experiments.
 *
 * @since 0.3.0
 */
public final class JdmTrainer {
    private final int actionCount;
    private final int featureCount;
    private final float learningRate;
    private final int epochs;

    public JdmTrainer(int actionCount, int featureCount, float learningRate, int epochs) {
        if (actionCount <= 0 || featureCount <= 0 || learningRate <= 0f || epochs <= 0) {
            throw new JdmModelException("trainer dimensions, learning rate and epochs must be positive");
        }
        this.actionCount = actionCount;
        this.featureCount = featureCount;
        this.learningRate = learningRate;
        this.epochs = epochs;
    }

    public JdmModel train(List<JdmTrainingExample> examples) {
        if (examples.isEmpty()) {
            throw new JdmModelException("training needs at least one example");
        }
        float[][] weights = new float[actionCount][featureCount];
        float[] biases = new float[actionCount];
        for (int epoch = 0; epoch < epochs; epoch++) {
            var model = new JdmModel(weights, biases);
            var inference = new JdmInference(model);
            for (JdmTrainingExample example : examples) {
                float[] features = example.features();
                int[] legalActions = example.legalActions();
                validate(example, features, legalActions);
                int selected = inference.evaluate(features, legalActions, legalActions.length);
                if (selected == example.expectedAction()) {
                    continue;
                }
                update(weights, biases, example.expectedAction(), features, learningRate);
                update(weights, biases, selected, features, -learningRate);
            }
        }
        return new JdmModel(weights, biases);
    }

    private void validate(JdmTrainingExample example, float[] features, int[] legalActions) {
        if (features.length != featureCount) {
            throw new JdmModelException("example feature count must be %d, not %d".formatted(featureCount, features.length));
        }
        if (legalActions.length == 0) {
            throw new JdmModelException("example needs at least one legal action");
        }
        boolean expectedIsLegal = false;
        for (int action : legalActions) {
            if (action < 0 || action >= actionCount) {
                throw new JdmModelException("example contains an action outside the model");
            }
            expectedIsLegal |= action == example.expectedAction();
        }
        if (!expectedIsLegal) {
            throw new JdmModelException("expected action must be legal");
        }
    }

    private void update(float[][] weights, float[] biases, int action, float[] features, float amount) {
        biases[action] += amount;
        for (int feature = 0; feature < featureCount; feature++) {
            weights[action][feature] += amount * features[feature];
        }
    }
}
