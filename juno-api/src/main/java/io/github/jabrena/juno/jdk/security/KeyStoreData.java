package io.github.jabrena.juno.jdk.security;

import org.jspecify.annotations.Nullable;

/** Board transport access to data held by the JDK-shaped {@link KeyStore}. */
public final class KeyStoreData {
    private KeyStoreData() {}

    public static @Nullable String pem(KeyStore store) {
        return store.pem();
    }

    public static byte @Nullable [] serverPrivateKey(KeyStore store) {
        return store.serverPrivateKey();
    }

    public static int serverPrivateKeyLength(KeyStore store) {
        return store.serverPrivateKeyLength();
    }

    public static @Nullable String serverCertificate(KeyStore store) {
        return store.serverCertificate();
    }

}
