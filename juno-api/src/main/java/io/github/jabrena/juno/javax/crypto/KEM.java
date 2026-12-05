package io.github.jabrena.juno.javax.crypto;

import io.github.jabrena.juno.hardware.internal.NativeMlKem;

/**
 * The allocation-free board subset of {@code javax.crypto.KEM}.
 *
 * <p>Only standardized ML-KEM encodings are exposed. Every byte array is caller-owned and must have exactly the
 * size documented by the selected parameter set; the provider never creates a key, ciphertext, or secret object.
 * This API performs standalone application-level key establishment and does not change the board's HTTPS/TLS
 * protocol.</p>
 */
public final class KEM {
    /** ML-KEM-512, the first provider-backed parameter set. */
    public static final int ML_KEM_512 = 512;
    public static final int ML_KEM_512_PUBLIC_KEY_BYTES = 800;
    public static final int ML_KEM_512_PRIVATE_KEY_BYTES = 1632;
    public static final int ML_KEM_512_CIPHERTEXT_BYTES = 768;
    public static final int SHARED_SECRET_BYTES = 32;

    private KEM() {
    }

    /** Generates an ML-KEM-512 key pair into the supplied buffers. Returns zero on success. */
    public static int generateKeyPair(int parameterSet, byte[] publicKey, byte[] privateKey) {
        requireParameterSet(parameterSet);
        requireLength("publicKey", publicKey, ML_KEM_512_PUBLIC_KEY_BYTES);
        requireLength("privateKey", privateKey, ML_KEM_512_PRIVATE_KEY_BYTES);
        return NativeMlKem.keyPair(publicKey, privateKey);
    }

    /** Encapsulates a shared secret for {@code publicKey}. Returns zero on success. */
    public static int encapsulate(int parameterSet, byte[] ciphertext, byte[] sharedSecret, byte[] publicKey) {
        requireParameterSet(parameterSet);
        requireLength("ciphertext", ciphertext, ML_KEM_512_CIPHERTEXT_BYTES);
        requireLength("sharedSecret", sharedSecret, SHARED_SECRET_BYTES);
        requireLength("publicKey", publicKey, ML_KEM_512_PUBLIC_KEY_BYTES);
        return NativeMlKem.encapsulate(ciphertext, sharedSecret, publicKey);
    }

    /** Decapsulates a shared secret from {@code ciphertext}. Returns zero on success. */
    public static int decapsulate(int parameterSet, byte[] sharedSecret, byte[] ciphertext, byte[] privateKey) {
        requireParameterSet(parameterSet);
        requireLength("sharedSecret", sharedSecret, SHARED_SECRET_BYTES);
        requireLength("ciphertext", ciphertext, ML_KEM_512_CIPHERTEXT_BYTES);
        requireLength("privateKey", privateKey, ML_KEM_512_PRIVATE_KEY_BYTES);
        return NativeMlKem.decapsulate(sharedSecret, ciphertext, privateKey);
    }

    private static void requireParameterSet(int parameterSet) {
        if (parameterSet != ML_KEM_512) {
            throw new IllegalArgumentException("Unsupported ML-KEM parameter set: ML-KEM-" + parameterSet);
        }
    }

    private static void requireLength(String name, byte[] value, int expected) {
        if (value.length != expected) {
            throw new IllegalArgumentException(name + " must contain exactly " + expected + " bytes");
        }
    }
}
