package io.github.jabrena.juno;

import java.util.Set;

/**
 * The HTTP schemes and optional client features found in reachable board-side code.
 *
 * <p>This is link-time evidence only. It describes what the generated program may use; it does not claim that a
 * remote server, certificate chain or board firmware will complete a connection.
 *
 * @param schemes schemes reachable by the program's HTTP client
 * @param features optional HTTP client features reachable by the program
 * @since 0.3.0
 */
public record HttpReachability(Set<Scheme> schemes, Set<Feature> features) {

    public HttpReachability {
        schemes = Set.copyOf(schemes);
        features = Set.copyOf(features);
    }

    /** A scheme used by a reachable HTTP request. */
    public enum Scheme {
        HTTP,
        HTTPS,
        UNKNOWN
    }

    /** An optional HTTP client behavior used by reachable code. */
    public enum Feature {
        RESPONSE_HEADERS,
        REDIRECTS,
        /** Redirects followed with {@code Redirect.ALWAYS}, which may leave {@code https} for {@code http}. */
        DOWNGRADING_REDIRECTS,
        CUSTOM_METHODS,
        TIMEOUTS,
        CUSTOM_TRUST
    }

    /** Whether reachable code can issue a plain HTTP request. */
    public boolean usesHttp() {
        return schemes.contains(Scheme.HTTP);
    }

    /** Whether reachable code can issue an HTTPS request. */
    public boolean usesHttps() {
        return schemes.contains(Scheme.HTTPS);
    }
}
