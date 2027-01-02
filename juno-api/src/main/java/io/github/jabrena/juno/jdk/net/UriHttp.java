package io.github.jabrena.juno.jdk.net;

/**
 * Board-only HTTP view of a URI; kept outside the JDK-shaped {@link URI} API.
 *
 * @since 0.3.0
 */
public final class UriHttp {
    private UriHttp() {}

    /** Returns whether the URI uses HTTPS. */
    public static boolean isSecure(URI uri) {
        return uri.isSecure();
    }

    /** Returns whether the URI uses HTTP. */
    public static boolean isHttp(URI uri) {
        return uri.isHttp();
    }

    /** Returns the effective connection port for the URI. */
    public static int connectPort(URI uri) {
        return uri.connectPort();
    }

    /** Returns the request target component used by the board HTTP transport. */
    public static String requestTarget(URI uri) {
        return uri.requestTarget();
    }

    /** Returns the authority target component used by the board HTTP transport. */
    public static String authorityTarget(URI uri) {
        return uri.authorityTarget();
    }
}
