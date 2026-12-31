package io.github.jabrena.juno.dm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdmValidationTest {
    @Test
    void rejectsInvalidModelShapesAndScores() {
        assertThatThrownBy(() -> new JdmModel(new float[0][], new float[0]))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmModel(new float[][] {{}, {}}, new float[] {0f, 0f}))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmModel(new float[][] {{1f}}, new float[0]))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmModel(new float[][] {{1f}, {1f, 2f}}, new float[] {0f, 0f}))
                .isInstanceOf(JdmModelException.class);

        var model = new JdmModel(new float[][] {{1f}}, new float[] {0f});
        assertThatThrownBy(() -> model.score(0, new float[0], 1)).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> model.score(0, new float[] {1f}, 2)).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> model.score(1, new float[] {1f}, 1)).isInstanceOf(JdmModelException.class);
        assertThat(model).isEqualTo(new JdmModel(new float[][] {{1f}}, new float[] {0f}));
        assertThat(model).hasSameHashCodeAs(new JdmModel(new float[][] {{1f}}, new float[] {0f}));
        assertThat(model).isNotEqualTo("not a model");
    }

    @Test
    void rejectsInvalidInferenceBuffersAndPreservesTies() {
        var model = new JdmModel(new float[][] {{1f}, {1f}}, new float[] {0f, 0f});
        var inference = new JdmInference(model);
        var quantized = new QuantizedJdmInference(QuantizedJdmModel.from(model));

        assertThat(inference.evaluate(new float[] {1f}, new int[] {0, 1}, 2)).isEqualTo(0);
        assertThatThrownBy(() -> inference.evaluate(new float[] {1f}, new int[] {0}, 0))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> inference.evaluate(new float[] {1f}, new int[] {0}, 2))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> quantized.evaluate(new float[] {1f}, new int[] {0}, 0))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> quantized.evaluate(new float[] {1f}, new int[] {2}, 1))
                .isInstanceOf(JdmModelException.class);
    }

    @Test
    void validatesTrainerConfigurationAndExamples() {
        assertThatThrownBy(() -> new JdmTrainer(0, 1, 1f, 1)).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmTrainer(1, 0, 1f, 1)).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmTrainer(1, 1, 0f, 1)).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> new JdmTrainer(1, 1, 1f, 0)).isInstanceOf(JdmModelException.class);

        var trainer = new JdmTrainer(2, 1, 1f, 1);
        assertThatThrownBy(() -> trainer.train(List.of())).isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> trainer.train(List.of(new JdmTrainingExample(new float[0], new int[] {0}, 0))))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> trainer.train(List.of(new JdmTrainingExample(new float[] {1f}, new int[0], 0))))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> trainer.train(List.of(new JdmTrainingExample(new float[] {1f}, new int[] {2}, 0))))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> trainer.train(List.of(new JdmTrainingExample(new float[] {1f}, new int[] {0}, 1))))
                .isInstanceOf(JdmModelException.class);
    }

    @Test
    void quantizationHandlesAnAllZeroActionRowAndTrainingExampleCopiesBuffers() {
        var model = QuantizedJdmModel.from(new JdmModel(
                new float[][] {{0f, 0f}, {1f, 0f}}, new float[] {0f, 0f}));
        assertThat(model.score(0, new float[] {1f, 1f}, 2)).isZero();

        float[] features = {1f};
        int[] actions = {0, 1};
        var example = new JdmTrainingExample(features, actions, 1);
        features[0] = 2f;
        actions[0] = 1;
        assertThat(example.features()).containsExactly(1f);
        assertThat(example.legalActions()).containsExactly(0, 1);
        assertThat(example.expectedAction()).isEqualTo(1);
    }

    @Test
    void rejectsJdm1HeadersWithWrongMagicVersionDimensionsOrLength() {
        var codec = new JdmModelCodec();
        assertThatThrownBy(() -> codec.read(new byte[] {'X', 'D', 'M', '1', 1, 0, 1, 0, 1}))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> codec.read(new byte[] {'J', 'E', 'V', '1', 1, 0, 1, 0, 1}))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> codec.read(new byte[] {'J', 'D', 'M', '1', 2, 0, 1, 0, 1}))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> codec.read(new byte[] {'J', 'D', 'M', '1', 1, 0, 0, 0, 1}))
                .isInstanceOf(JdmModelException.class);
        assertThatThrownBy(() -> codec.read(new byte[] {'J', 'D', 'M', '1', 1, 0, 1, 0, 1, 0}))
                .isInstanceOf(JdmModelException.class);
    }
}
