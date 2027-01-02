package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsCapabilities;
import io.github.jabrena.juno.board.TlsPolicy;

import java.util.EnumSet;
import java.util.Set;

/**
 * The TLS policy a program follows and the compiler evidence about it, decided from the program's own code and the
 * board's TLS capabilities. As on the JDK, nothing outside the program selects the policy.
 *
 * @since 0.3.0
 */
public record TlsPolicyEvaluation(TlsPolicy policy, Set<Finding> findings) {

    public TlsPolicyEvaluation {
        findings = findings.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(findings));
    }

    /** Evaluates {@code reachability} on a board with {@code capabilities}. */
    public static TlsPolicyEvaluation evaluate(HttpReachability reachability, TlsCapabilities capabilities) {
        EnumSet<Finding> findings = EnumSet.noneOf(Finding.class);
        if (reachability.usesHttp()) {
            findings.add(Finding.PLAIN_HTTP);
        }
        if (reachability.schemes().contains(HttpReachability.Scheme.UNKNOWN)) {
            findings.add(Finding.UNKNOWN_SCHEME);
        }
        if (reachability.features().contains(HttpReachability.Feature.DOWNGRADING_REDIRECTS)) {
            findings.add(Finding.REDIRECT_DOWNGRADE);
        }
        if (reachesHttps(reachability)) {
            if (unproven(capabilities.certificateChainValidation())) {
                findings.add(Finding.CERTIFICATE_VALIDATION_UNPROVEN);
            }
            if (unproven(capabilities.hostnameVerification())) {
                findings.add(Finding.HOSTNAME_VERIFICATION_UNPROVEN);
            }
            if (unproven(capabilities.certificateValidityDates())) {
                findings.add(Finding.CERTIFICATE_DATES_UNPROVEN);
            }
            if (capabilities.trustAnchors() == TlsCapabilities.TrustAnchors.UNKNOWN
                    || capabilities.trustAnchors() == TlsCapabilities.TrustAnchors.UNSUPPORTED) {
                findings.add(Finding.TRUST_SOURCE_UNPROVEN);
            }
        }
        if (reachesHttps(reachability)
                && capabilities.certificateChainValidation() == TlsCapabilities.Assurance.UNAVAILABLE) {
            findings.add(Finding.NO_TLS_CLIENT);
        }
        return new TlsPolicyEvaluation(derive(reachability), findings);
    }

    /**
     * The policy {@code reachability} shows, strongest evidence of leaving HTTPS first: any way out of HTTPS is
     * {@link TlsPolicy#AUDIT}; otherwise trust of the program's own is {@link TlsPolicy#STRICT_TLS}, a redirect policy
     * of its own {@link TlsPolicy#HTTPS_ONLY}, and the client's defaults {@link TlsPolicy#DEFAULT}.
     */
    public static TlsPolicy derive(HttpReachability reachability) {
        if (reachability.usesHttp() || reachability.schemes().contains(HttpReachability.Scheme.UNKNOWN)
                || reachability.features().contains(HttpReachability.Feature.DOWNGRADING_REDIRECTS)) {
            return TlsPolicy.AUDIT;
        }
        if (reachability.features().contains(HttpReachability.Feature.CUSTOM_TRUST)) {
            return TlsPolicy.STRICT_TLS;
        }
        if (reachability.features().contains(HttpReachability.Feature.REDIRECTS)) {
            return TlsPolicy.HTTPS_ONLY;
        }
        return TlsPolicy.DEFAULT;
    }

    private static boolean reachesHttps(HttpReachability reachability) {
        return reachability.usesHttps() || reachability.schemes().contains(HttpReachability.Scheme.UNKNOWN);
    }

    private static boolean unproven(TlsCapabilities.Assurance assurance) {
        return assurance == TlsCapabilities.Assurance.UNKNOWN || assurance == TlsCapabilities.Assurance.UNAVAILABLE;
    }

    /**
     * Fails the build when reachable HTTPS has no TLS client on the board, as a JDK client fails its handshake: every
     * other finding is reported and the program builds.
     */
    public void rejectIfNeeded() {
        if (findings.contains(Finding.NO_TLS_CLIENT)) {
            throw new CompileException("The program can send HTTPS requests, but the board has no TLS client to"
                    + " verify the server: use a board with one, or remove the https requests");
        }
    }

    /** One compiler-provable TLS issue. */
    public enum Finding {
        /** A request may go to an {@code http} URI. */
        PLAIN_HTTP,
        /** A request's scheme is known only at runtime. */
        UNKNOWN_SCHEME,
        /** The program follows redirects with {@code Redirect.ALWAYS}, which may follow an https→http downgrade. */
        REDIRECT_DOWNGRADE,
        /** HTTPS is reachable and the board cannot prove it validates the certificate chain. */
        CERTIFICATE_VALIDATION_UNPROVEN,
        /** HTTPS is reachable and the board cannot prove it verifies the host name. */
        HOSTNAME_VERIFICATION_UNPROVEN,
        /** HTTPS is reachable and the board cannot prove it checks certificate validity dates. */
        CERTIFICATE_DATES_UNPROVEN,
        /** HTTPS is reachable and the board's trust anchors are unknown or unsupported. */
        TRUST_SOURCE_UNPROVEN,
        /** HTTPS is reachable and the board has no TLS client: the build fails. */
        NO_TLS_CLIENT
    }
}
