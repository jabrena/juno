package io.github.jabrena.juno.javax.net.ssl;

import org.jspecify.annotations.Nullable;

/**
 * A JDK-style trust-manager marker that adds one primary and one backup SubjectPublicKeyInfo pin. The board TLS runtime
 * still performs its normal certificate-chain, hostname and date validation before checking these pins.
 */
public final class SpkiPinningTrustManager implements TrustManager {
    private final @Nullable String primary;
    private final @Nullable String backup;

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
