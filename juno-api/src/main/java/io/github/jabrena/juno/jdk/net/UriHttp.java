package io.github.jabrena.juno.jdk.net;

/** Board-only HTTP view of a URI; kept outside the JDK-shaped {@link URI} API. */
public final class UriHttp {
    private UriHttp() {}

    public static boolean isSecure(URI uri) {
        return uri.isSecure();
    }

    public static boolean isHttp(URI uri) {
        return uri.isHttp();
    }

    public static int connectPort(URI uri) {
        return uri.connectPort();
    }

    public static String requestTarget(URI uri) {
        return uri.requestTarget();
    }

    public static String authorityTarget(URI uri) {
        return uri.authorityTarget();
    }
}
