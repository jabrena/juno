package io.github.jabrena.juno.usecases.ai.dm.connectfour;

import io.github.jabrena.juno.dm.JdmModel;
import io.github.jabrena.juno.dm.JdmTrainingExample;
import io.github.jabrena.juno.dm.QuantizedJdmModel;
import io.github.jabrena.juno.dm.SharedWeightJdmTrainer;

import java.util.ArrayList;
import java.util.List;

/**
 * Trains the Connect Four JDM1 model: 7 actions, one per column, over {@link ConnectFourFeatures}. The columns share one
 * set of {@value ConnectFourFeatures#PER_COLUMN} weights, because a winning or blocking move means the same in every
 * column.
 */
public final class ConnectFourModelFactory {
    private final ConnectFourFeatures features;
    private final SharedWeightJdmTrainer trainer;

    public ConnectFourModelFactory(ConnectFourFeatures features, SharedWeightJdmTrainer trainer) {
        this.features = features;
        this.trainer = trainer;
    }

    public JdmModel trainedModel(ConnectFourDataset dataset) {
        List<JdmTrainingExample> examples = new ArrayList<>(dataset.size());
        for (ConnectFourDataset.Labelled labelled : dataset.examples()) {
            ConnectFourPosition position = labelled.position();
            examples.add(new JdmTrainingExample(features.of(position), position.legalActions(), labelled.action()));
        }
        return trainer.train(examples);
    }

    public QuantizedJdmModel quantizedModel(ConnectFourDataset dataset) {
        return QuantizedJdmModel.from(trainedModel(dataset));
    }
}
