package io.github.jabrena.juno.jdk.security.spec;

/**
 * An EC private key in PKCS#8 DER form.
 *
 * @since 0.1.0
 */
public final class PKCS8EncodedKeySpec implements KeySpec {
    private final byte[] encoded;
    private final int length;

    /** A key specification for the DER bytes in {@code encodedKey}. */
    public PKCS8EncodedKeySpec(byte[] encodedKey) {
        encoded = encodedKey;
        length = encodedKey.length;
    }

    /** The DER bytes. */
    public byte[] getEncoded() {
        return encoded;
    }

    /** The length of the DER encoding, read from its outer length field. */
    int encodedLength() {
        return length;
    }
}
