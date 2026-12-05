package io.github.jabrena.juno.javax.crypto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class KEMTest {
    @Test
    void rejectsUnknownParameterSetBeforeNativeProvider() {
        assertThatIllegalArgumentException().isThrownBy(() -> KEM.generateKeyPair(768,
                new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES], new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES]))
                .withMessage("Unsupported ML-KEM parameter set: ML-KEM-768");
    }

    @Test
    void rejectsIncorrectCallerOwnedBuffers() {
        assertThatIllegalArgumentException().isThrownBy(() -> KEM.generateKeyPair(KEM.ML_KEM_512,
                new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES - 1], new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES]))
                .withMessage("publicKey must contain exactly 800 bytes");
    }
}
