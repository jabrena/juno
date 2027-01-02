package io.github.jabrena.juno.backend.runtime.spi;

/**
 * Which certificates a program's HTTPS client can check a server against, decided when the program is linked.
 *
 * @since 0.3.0
 */
public enum HttpsTrust {
    /** The board's own roots only: the program never changes the client's trust. */
    BOARD,
    /** The board's own roots, or the program's certificates for a client that has them, such as next to an SPKI pin. */
    BOARD_AND_PROGRAM,
    /** The program's own certificates only, so the board's roots are left out to save flash. */
    PROGRAM;

    /** Whether the board's own roots are linked. */
    public boolean usesBoardRoots() {
        return this != PROGRAM;
    }

    /** Whether the program links {@link CoreRuntime#httpsTrustHelpers}, which declares the certificate it installs. */
    public boolean usesProgramTrust() {
        return this != BOARD;
    }
}
