package io.github.jabrena.juno.dm;

/** One labelled state used by the host-side JDM1 trainer. */
public final class JdmTrainingExample {
    private final float[] features;
    private final int[] legalActions;
    private final int expectedAction;

    public JdmTrainingExample(float[] features, int[] legalActions, int expectedAction) {
        this.features = features.clone();
        this.legalActions = legalActions.clone();
        this.expectedAction = expectedAction;
    }

    public float[] features() {
        return features.clone();
    }

    public int[] legalActions() {
        return legalActions.clone();
    }

    public int expectedAction() {
        return expectedAction;
    }
}
