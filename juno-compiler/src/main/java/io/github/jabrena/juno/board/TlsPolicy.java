package io.github.jabrena.juno.board;

/**
 * The TLS policy a program follows, as its own code states it: there is no build option, as the JDK has none. The
 * compiler reads it from what the program does with {@code java.net.http} and reports it (see
 * {@code TlsPolicyEvaluation#derive}).
 *
 * @since 0.3.0
 */
public enum TlsPolicy {
    /** HTTPS through the client's defaults: the board's own roots, and redirects never followed. */
    DEFAULT("default"),
    /**
     * The program can leave HTTPS: a plain {@code http} request, a scheme known only at runtime, or
     * {@code Redirect.ALWAYS}, which follows an https→http downgrade. It builds, and the report and CBOM list each
     * finding, as a JDK program is audited by its TLS events rather than stopped.
     */
    AUDIT("audit"),
    /** HTTPS only, with a redirect policy of its own that never leaves HTTPS ({@code Redirect.NORMAL} or {@code NEVER}). */
    HTTPS_ONLY("https-only"),
    /** HTTPS only, with trust of its own given through {@code HttpClient.Builder.sslContext}: SPKI pins or its own CA. */
    STRICT_TLS("strict-tls");

    private final String id;

    TlsPolicy(String id) {
        this.id = id;
    }

    /** The policy's name in the report and the CBOM. */
    public String id() {
        return id;
    }
}
