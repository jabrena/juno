package io.github.jabrena.juno.hardware.internal;

/** Compiler-facing ML-KEM provider boundary. The generated board shim supplies the approved native provider. */
public final class NativeMlKem {
    private NativeMlKem() {
    }

    public static native int keyPair(byte[] publicKey, byte[] privateKey);

    public static native int encapsulate(byte[] ciphertext, byte[] sharedSecret, byte[] publicKey);

    public static native int decapsulate(byte[] sharedSecret, byte[] ciphertext, byte[] privateKey);
}
