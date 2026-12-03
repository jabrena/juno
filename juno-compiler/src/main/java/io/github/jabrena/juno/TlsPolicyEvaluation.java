package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsCapabilities;
import io.github.jabrena.juno.board.TlsPolicy;

import java.util.EnumSet;
import java.util.Set;

/** Deterministic compiler evidence and findings for one selected TLS policy. */
public record TlsPolicyEvaluation(TlsPolicy policy, Set<Finding> findings) {

    public TlsPolicyEvaluation {
        findings = findings.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(findings));
    }

    public static TlsPolicyEvaluation evaluate(TlsPolicy policy, HttpReachability reachability,
                                                TlsCapabilities capabilities) {
        EnumSet<Finding> findings = EnumSet.noneOf(Finding.class);
        if (reachability.usesHttp()) {
            findings.add(Finding.PLAIN_HTTP);
        }
        if (reachability.schemes().contains(HttpReachability.Scheme.UNKNOWN)) {
            findings.add(Finding.UNKNOWN_SCHEME);
        }
        if (reachability.features().contains(HttpReachability.Feature.REDIRECTS)) {
            findings.add(Finding.REDIRECT_POLICY_UNPROVEN);
        }
        if (reachability.usesHttps()) {
            if (capabilities.certificateChainValidation() == TlsCapabilities.Assurance.UNKNOWN
                    || capabilities.certificateChainValidation() == TlsCapabilities.Assurance.UNAVAILABLE) {
                findings.add(Finding.CERTIFICATE_VALIDATION_UNPROVEN);
            }
            if (capabilities.hostnameVerification() == TlsCapabilities.Assurance.UNKNOWN
                    || capabilities.hostnameVerification() == TlsCapabilities.Assurance.UNAVAILABLE) {
                findings.add(Finding.HOSTNAME_VERIFICATION_UNPROVEN);
            }
            if (capabilities.certificateValidityDates() == TlsCapabilities.Assurance.UNKNOWN
                    || capabilities.certificateValidityDates() == TlsCapabilities.Assurance.UNAVAILABLE) {
                findings.add(Finding.CERTIFICATE_DATES_UNPROVEN);
            }
            if (capabilities.trustAnchors() == TlsCapabilities.TrustAnchors.UNKNOWN
                    || capabilities.trustAnchors() == TlsCapabilities.TrustAnchors.UNSUPPORTED) {
                findings.add(Finding.TRUST_SOURCE_UNPROVEN);
            }
        }
        return new TlsPolicyEvaluation(policy, findings);
    }

    /** Whether the selected policy permits the reachable program. */
    public boolean allowed() {
        return findings.isEmpty() || policy == TlsPolicy.DEFAULT || policy == TlsPolicy.AUDIT;
    }

    /** Throws the deterministic compiler diagnostic for an enforcing policy. */
    public void rejectIfNeeded() {
        if (!allowed()) {
            throw new CompileException("TLS policy '" + policy.id() + "' rejected reachable operations: " + findings);
        }
    }

    /** One compiler-provable policy issue. */
    public enum Finding {
        PLAIN_HTTP,
        UNKNOWN_SCHEME,
        REDIRECT_POLICY_UNPROVEN,
        CERTIFICATE_VALIDATION_UNPROVEN,
        HOSTNAME_VERIFICATION_UNPROVEN,
        CERTIFICATE_DATES_UNPROVEN,
        TRUST_SOURCE_UNPROVEN
    }
}
