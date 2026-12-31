package io.github.jabrena.juno.usecases.ai.dm.tictactoe;

import io.github.jabrena.juno.dm.JdmInference;
import io.github.jabrena.juno.dm.QuantizedJdmInference;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicTacToeModelTest {
    @Test
    void invalidPositionsAreRejected() {
        assertThatThrownBy(() -> new TicTacToePosition(1 << TicTacToePosition.BOARD_SIZE, 0, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(1, 1, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(0, 1, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(0, 0, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(7, 88, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(27, 7, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidMovesAreRejected() {
        assertThatThrownBy(() -> TicTacToePosition.empty().play(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TicTacToePosition.empty().play(TicTacToePosition.BOARD_SIZE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TicTacToePosition.empty().play(0).play(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TicTacToePosition(7, 24, false).play(8))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exhaustiveDatasetContainsEveryReachableNonTerminalPosition() {
        var dataset = TicTacToeDataset.exhaustive();

        assertThat(dataset.size()).isEqualTo(4520);
        assertThat(dataset.positions()).allMatch(position -> !position.isTerminal());
    }

    @Test
    void referenceModelMatchesTheMinimaxOracle() {
        var dataset = TicTacToeDataset.exhaustive();
        var oracle = new TicTacToeOracle();
        var model = new TicTacToeModelFactory(oracle).referenceModel(dataset);
        var inference = new JdmInference(model);
        var features = new float[dataset.size()];

        for (int index = 0; index < dataset.size(); index++) {
            TicTacToePosition position = dataset.positions().get(index);
            features[index] = 1f;
            int selected = inference.evaluate(features, position.legalActions(), position.legalActionCount());
            features[index] = 0f;

            assertThat(oracle.utility(position, selected))
                    .as("position %s selected action %d", position, selected)
                    .isEqualTo(oracle.bestUtility(position));
        }
    }

    @Test
    void quantizedReferenceModelPreservesTheMinimaxOracle() {
        var dataset = TicTacToeDataset.exhaustive();
        var oracle = new TicTacToeOracle();
        var model = new TicTacToeModelFactory(oracle).quantizedModel(dataset);
        var inference = new QuantizedJdmInference(model);
        var features = new float[dataset.size()];

        for (int index = 0; index < dataset.size(); index++) {
            TicTacToePosition position = dataset.positions().get(index);
            features[index] = 1f;
            int selected = inference.evaluate(features, position.legalActions(), position.legalActionCount());
            features[index] = 0f;

            assertThat(oracle.utility(position, selected))
                    .as("position %s selected action %d", position, selected)
                    .isEqualTo(oracle.bestUtility(position));
        }
    }

    @Test
    void trackedArtifactMatchesTheCanonicalModelFactory() throws Exception {
        byte[] artifact = Files.readAllBytes(Path.of("src/main/resources/ai/dm/TIC_TAC_TOE.JDM1"));
        assertThat(Arrays.equals(TicTacToeModelArtifact.encoded(), artifact)).isTrue();
    }
}
