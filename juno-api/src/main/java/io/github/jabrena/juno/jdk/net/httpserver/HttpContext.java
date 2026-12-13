package io.github.jabrena.juno.jdk.net.httpserver;

import org.jspecify.annotations.Nullable;

/**
 * A registered path prefix and its request handler. The prefix's length, hash and last character are taken once, when
 * the context is registered, so dispatch can rule most contexts out without reading the request path character by
 * character: on the board each {@code length()} and {@code charAt()} measures the whole string.
 */
public final class HttpContext {
    private final String path;
    private final int pathLength;
    private final int pathHash;
    private final char lastChar;
    private final HttpHandler handler;
    private @Nullable HttpContext next;

    HttpContext(String path, HttpHandler handler, @Nullable HttpContext next) {
        this.path = path;
        this.pathLength = path.length();
        this.pathHash = path.hashCode();
        this.lastChar = pathLength == 0 ? 0 : path.charAt(pathLength - 1);
        this.handler = handler;
        this.next = next;
    }

    String path() {
        return path;
    }

    /**
     * Whether a request path of {@code length} characters and hash {@code hash} starts with this context's prefix. A
     * path as long as the prefix matches only when equal, which the hash settles for nearly every other context; a
     * longer path is compared from the prefix's last character backwards, since sibling routes such as
     * {@code /api/led} and {@code /api/lcd} share their start.
     */
    boolean matches(String requestPath, int length, int hash) {
        if (pathLength > length) return false;
        if (pathLength == length) return pathHash == hash && path.equals(requestPath);
        if (pathLength == 0) return true;
        if (requestPath.charAt(pathLength - 1) != lastChar) return false;
        for (int index = pathLength - 2; index >= 0; index--) {
            if (requestPath.charAt(index) != path.charAt(index)) return false;
        }
        return true;
    }

    HttpHandler handler() {
        return handler;
    }

    @Nullable HttpContext next() {
        return next;
    }

    void next(@Nullable HttpContext context) {
        next = context;
    }
}
