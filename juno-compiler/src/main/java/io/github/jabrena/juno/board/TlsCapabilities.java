package io.github.jabrena.juno.board;

import java.util.Objects;

/**
 * Board-native TLS properties known to the compiler.
 *
 * <p>The values describe the transport that Juno links, not a promise that every future board-core release keeps the
 * same configuration. {@link Assurance#NATIVE_DEPENDENT} is therefore deliberately different from a guaranteed
 * property and is reported as such until a board-specific probe can prove it.
 *
 * @since 0.3.0
 */
public record TlsCapabilities(String implementation, TlsVersion minimumVersion, TlsVersion maximumVersion,
                              Assurance certificateChainValidation, Assurance hostnameVerification,
                              Assurance certificateValidityDates, TrustAnchors trustAnchors,
                              ClientCertificates clientCertificates, String trustBundleIdentity,
                              String trustBundleHash) {

    public TlsCapabilities {
        Objects.requireNonNull(implementation, "implementation");
        Objects.requireNonNull(minimumVersion, "minimumVersion");
        Objects.requireNonNull(maximumVersion, "maximumVersion");
        Objects.requireNonNull(certificateChainValidation, "certificateChainValidation");
        Objects.requireNonNull(hostnameVerification, "hostnameVerification");
        Objects.requireNonNull(certificateValidityDates, "certificateValidityDates");
        Objects.requireNonNull(trustAnchors, "trustAnchors");
        Objects.requireNonNull(clientCertificates, "clientCertificates");
        Objects.requireNonNull(trustBundleIdentity, "trustBundleIdentity");
        Objects.requireNonNull(trustBundleHash, "trustBundleHash");
    }

    /** Capabilities for a board without a TLS client. */
    public static TlsCapabilities unavailable() {
        return new TlsCapabilities("none", TlsVersion.UNKNOWN, TlsVersion.UNKNOWN, Assurance.UNAVAILABLE,
                Assurance.UNAVAILABLE, Assurance.UNAVAILABLE, TrustAnchors.UNSUPPORTED,
                ClientCertificates.UNSUPPORTED, "none", "none");
    }

    /** A property whose strength is known to the compiler. */
    public enum Assurance {
        GUARANTEED,
        NATIVE_DEPENDENT,
        UNKNOWN,
        UNAVAILABLE
    }

    /** TLS protocol versions relevant to the current board support matrix. */
    public enum TlsVersion {
        TLS_1_2,
        TLS_1_3,
        UNKNOWN
    }

    /** How the TLS client obtains its trust anchors. */
    public enum TrustAnchors {
        BUNDLED_ROOTS,
        CUSTOM_SUPPORTED,
        UNKNOWN,
        UNSUPPORTED
    }

    /** Whether the board can present a client certificate during TLS. */
    public enum ClientCertificates {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }
}
