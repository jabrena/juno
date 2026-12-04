package io.github.jabrena.juno.javax.crypto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MlKemHttpExchangeTest {
    @Test
    void acceptsOnlyOneCompleteMlKemCiphertext() {
        assertThat(MlKemHttpExchange.hasCiphertextLength(KEM.ML_KEM_512_CIPHERTEXT_BYTES)).isTrue();
        assertThat(MlKemHttpExchange.hasCiphertextLength(KEM.ML_KEM_512_CIPHERTEXT_BYTES - 1)).isFalse();
        assertThat(MlKemHttpExchange.hasCiphertextLength(KEM.ML_KEM_512_CIPHERTEXT_BYTES + 1)).isFalse();
    }

    @Test
    void rejectsMalformedCiphertextBeforeCallingTheProvider() {
        int status = MlKemHttpExchange.decapsulate(
                new byte[KEM.SHARED_SECRET_BYTES],
                new byte[KEM.ML_KEM_512_CIPHERTEXT_BYTES - 1],
                new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES]);

        assertThat(status).isEqualTo(MlKemHttpExchange.INVALID_CIPHERTEXT_LENGTH);
    }
}
