package io.github.jabrena.juno.dm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdmModelCodecTest {
    @Test
    void roundTripsAQuantizedJdm1Model() {
        var model = QuantizedJdmModel.from(new JdmModel(
                new float[][] {
                    {0.25f, 0.5f},
                    {0.5f, 0.75f}
                },
                new float[] {0.1f, -0.2f}));
        var codec = new JdmModelCodec();

        QuantizedJdmModel restored = codec.read(codec.write(model));

        var inference = new QuantizedJdmInference(restored);
        assertThat(inference.evaluate(new float[] {1f, 1f}, new int[] {0, 1}, 2)).isEqualTo(1);
    }

    @Test
    void rejectsMalformedJdm1Data() {
        var codec = new JdmModelCodec();

        assertThatThrownBy(() -> codec.read(new byte[] {'J', 'D', 'M', '1', 1, 0, 1, 0, 1}))
                .isInstanceOf(JdmModelException.class);
    }
}
