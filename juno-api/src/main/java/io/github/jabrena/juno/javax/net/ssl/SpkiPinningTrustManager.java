package io.github.jabrena.juno.javax.net.ssl;

import org.jspecify.annotations.Nullable;

/**
 * A JDK-style trust-manager marker that adds one primary and one backup SubjectPublicKeyInfo pin. The board TLS runtime
 * still performs its normal certificate-chain, hostname and date validation before checking these pins.
 *
 * <p>It has no JDK counterpart, so a program names this class directly while everything around it stays JDK types. It
 * therefore also implements the JDK's {@link javax.net.ssl.TrustManager}, so javac accepts it in the
 * {@code javax.net.ssl.TrustManager[]} given to {@code SSLContext.init}; on the board both names are the same interface.
 *
 * @since 0.3.0
 */
public final class SpkiPinningTrustManager implements TrustManager, javax.net.ssl.TrustManager {
    private final @Nullable String primary;
    private final @Nullable String backup;

    /**
     * Creates a trust manager that pins the server's SubjectPublicKeyInfo.
     *
     * @param primary the base64 SHA-256 digest of the expected SubjectPublicKeyInfo (43 or 44 characters), or
     *     {@code null} for no primary pin
     * @param backup the base64 SHA-256 digest of a backup SubjectPublicKeyInfo (43 or 44 characters), or {@code null}
     *     for no backup pin
     * @throws IllegalArgumentException if a non-null pin is not 43 or 44 characters long
     */
    public SpkiPinningTrustManager(@Nullable String primary, @Nullable String backup) {
        validate(primary);
        validate(backup);
        this.primary = primary;
        this.backup = backup;
    }

    static @Nullable String primaryOf(SpkiPinningTrustManager manager) {
        return manager.primary;
    }

    static @Nullable String backupOf(SpkiPinningTrustManager manager) {
        return manager.backup;
    }

    private static void validate(@Nullable String pin) {
        if (pin != null && pin.length() != 43 && pin.length() != 44) {
            throw new IllegalArgumentException("An SPKI pin must be 43 or 44 base64 characters");
        }
    }
}
