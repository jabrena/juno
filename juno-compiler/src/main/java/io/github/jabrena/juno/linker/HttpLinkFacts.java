package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.HttpReachability;

import java.util.EnumSet;
import java.util.Set;

/**
 * What a program does with {@code java.net.http}, as the linker decided it from the program's reachable code: the
 * answers to the {@code NativeHttpSchemes} and {@code NativeHttpFeatures} queries for that program (see
 * {@link HttpQueryFolding}).
 *
 * @param facts what the program does
 * @since 0.1.0
 */
record HttpLinkFacts(Set<Fact> facts) {
    /** Nothing: what the first linking pass assumes, so that no optional request code is linked. */
    static final HttpLinkFacts NONE = of();

    /** One thing a program may do with {@code java.net.http}, which code is linked only for. */
    enum Fact {
        /** A request may go to an {@code http} URI. */
        HTTP,
        /** A request may go to an {@code https} URI. */
        HTTPS,
        /** A request's URI scheme is produced at runtime and cannot be proven at link time. */
        UNKNOWN_SCHEME,
        /** The program reads a response's headers, or follows redirects, which read {@code Location}. */
        RESPONSE_HEADERS,
        /** The program asks a client to follow redirects. */
        REDIRECTS,
        /** The program names {@code Redirect.ALWAYS}, which follows a redirect from {@code https} to {@code http}. */
        REDIRECT_ALWAYS,
        /** The program sets a method of its own with {@code HttpRequest.Builder.method}, the one way to CONNECT. */
        CUSTOM_METHODS,
        /** The program sets a request or connect timeout. */
        TIMEOUTS,
        /** The program gives a client trust anchors of its own, with {@code HttpClient.Builder.sslContext}. */
        CUSTOM_TRUST,
        /** The program creates trust managers for certificates of its own, with a {@code TrustManagerFactory}. */
        TRUSTED_CERTIFICATES,
        /** The program creates an {@code SpkiPinningTrustManager}. */
        SPKI_PINS
    }

    HttpLinkFacts {
        facts = facts.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(facts));
    }

    static HttpLinkFacts of(Fact... facts) {
        return new HttpLinkFacts(Set.of(facts));
    }

    /** Whether the program does {@code fact}. */
    boolean has(Fact fact) {
        return facts.contains(fact);
    }

    /** These facts with {@code other}'s added. */
    HttpLinkFacts with(HttpLinkFacts other) {
        if (other.facts.isEmpty()) {
            return this;
        }
        EnumSet<Fact> union = EnumSet.copyOf(other.facts);
        union.addAll(facts);
        return new HttpLinkFacts(union);
    }

    HttpReachability reachability() {
        EnumSet<HttpReachability.Scheme> schemes = EnumSet.noneOf(HttpReachability.Scheme.class);
        EnumSet<HttpReachability.Feature> features = EnumSet.noneOf(HttpReachability.Feature.class);
        for (Fact fact : facts) {
            switch (fact) {
                case HTTP -> schemes.add(HttpReachability.Scheme.HTTP);
                case HTTPS -> schemes.add(HttpReachability.Scheme.HTTPS);
                case UNKNOWN_SCHEME -> schemes.add(HttpReachability.Scheme.UNKNOWN);
                case RESPONSE_HEADERS -> features.add(HttpReachability.Feature.RESPONSE_HEADERS);
                case REDIRECTS -> features.add(HttpReachability.Feature.REDIRECTS);
                case REDIRECT_ALWAYS -> features.add(HttpReachability.Feature.DOWNGRADING_REDIRECTS);
                case CUSTOM_METHODS -> features.add(HttpReachability.Feature.CUSTOM_METHODS);
                case TIMEOUTS -> features.add(HttpReachability.Feature.TIMEOUTS);
                case CUSTOM_TRUST -> features.add(HttpReachability.Feature.CUSTOM_TRUST);
                case TRUSTED_CERTIFICATES, SPKI_PINS -> {
                    // Both reach a client only through sslContext, which CUSTOM_TRUST reports.
                }
            }
        }
        return new HttpReachability(schemes, features);
    }
}
