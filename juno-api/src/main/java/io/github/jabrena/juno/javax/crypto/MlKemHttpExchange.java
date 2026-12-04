package io.github.jabrena.juno.javax.crypto;

/**
 * Fixed-buffer helpers for carrying an ML-KEM-512 exchange through an application-layer HTTP request. This type does
 * not modify HTTP or TLS and does not encrypt application data; it only keeps the protocol's exact buffer contract next
 * to the provider API.
 */
public final class MlKemHttpExchange {
    /** A successful provider operation. */
    public static final int SUCCESS = 0;
    /** The request or response does not contain exactly one ML-KEM-512 ciphertext. */
    public static final int INVALID_CIPHERTEXT_LENGTH = -1;
    /** The binary request body length required by the exchange endpoint. */
    public static final int CIPHERTEXT_BYTES = KEM.ML_KEM_512_CIPHERTEXT_BYTES;

    private MlKemHttpExchange() {
    }

    /** Whether {@code length} is a complete ML-KEM-512 ciphertext. */
    public static boolean hasCiphertextLength(int length) {
        return length == CIPHERTEXT_BYTES;
    }

    /** Encapsulates a client secret for the supplied server public key. */
    public static int encapsulate(byte[] ciphertext, byte[] sharedSecret, byte[] serverPublicKey) {
        return KEM.encapsulate(KEM.ML_KEM_512, ciphertext, sharedSecret, serverPublicKey);
    }

    /** Decapsulates the exact request ciphertext for the supplied server private key. */
    public static int decapsulate(byte[] sharedSecret, byte[] ciphertext, byte[] serverPrivateKey) {
        if (!hasCiphertextLength(ciphertext.length)) {
            return INVALID_CIPHERTEXT_LENGTH;
        }
        return KEM.decapsulate(KEM.ML_KEM_512, sharedSecret, ciphertext, serverPrivateKey);
    }
}
