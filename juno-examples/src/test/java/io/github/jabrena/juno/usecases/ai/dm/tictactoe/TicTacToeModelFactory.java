package io.github.jabrena.juno.usecases.ai.dm.tictactoe;

import io.github.jabrena.juno.dm.JdmModel;
import io.github.jabrena.juno.dm.QuantizedJdmModel;

import java.util.List;

/** Builds the deterministic one-hot reference model used to benchmark the JDM1 runtime. */
public final class TicTacToeModelFactory {
    private static final int ACTION_COUNT = TicTacToePosition.BOARD_SIZE;
    private final TicTacToeOracle oracle;

    public TicTacToeModelFactory(TicTacToeOracle oracle) {
        this.oracle = oracle;
    }

    public JdmModel referenceModel(TicTacToeDataset dataset) {
        List<TicTacToePosition> positions = dataset.positions();
        float[][] weights = new float[ACTION_COUNT][positions.size()];
        for (int feature = 0; feature < positions.size(); feature++) {
            TicTacToePosition position = positions.get(feature);
            for (int action : position.legalActions()) {
                weights[action][feature] = oracle.utility(position, action);
            }
        }
        return new JdmModel(weights, new float[ACTION_COUNT]);
    }

    public QuantizedJdmModel quantizedModel(TicTacToeDataset dataset) {
        return QuantizedJdmModel.from(referenceModel(dataset));
    }
}
