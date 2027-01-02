package io.github.jabrena.juno.jdk.security;

import org.jspecify.annotations.Nullable;

/**
 * Board transport access to data held by the JDK-shaped {@link KeyStore}.
 *
 * @since 0.3.0
 */
public final class KeyStoreData {
    private KeyStoreData() {}

    /** Returns the PEM representation held by the store, when present. */
    public static @Nullable String pem(KeyStore store) {
        return store.pem();
    }

    /** Returns the server private key bytes held by the store, when present. */
    public static byte @Nullable [] serverPrivateKey(KeyStore store) {
        return store.serverPrivateKey();
    }

    /** Returns the length of the server private key held by the store. */
    public static int serverPrivateKeyLength(KeyStore store) {
        return store.serverPrivateKeyLength();
    }

    /** Returns the server certificate in PEM form, when present. */
    public static @Nullable String serverCertificate(KeyStore store) {
        return store.serverCertificate();
    }

}
