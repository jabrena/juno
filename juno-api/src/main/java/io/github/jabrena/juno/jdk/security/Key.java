package io.github.jabrena.juno.jdk.security;

/**
 * Encoded board key.
 *
 * @since 0.1.0
 */
public interface Key {
    /** The key in its DER encoding. */
    byte[] getEncoded();
}
