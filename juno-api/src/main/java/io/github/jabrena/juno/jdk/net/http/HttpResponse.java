package io.github.jabrena.juno.jdk.net.http;

import io.github.jabrena.juno.jdk.net.URI;

import java.io.InputStream;

/**
 * The board-side {@code java.net.http.HttpResponse}: the status code and body of the last request a client sent. See
 * the package description for the subset.
 *
 * @param <T> the body type: {@code byte[]}, {@code String} or {@code InputStream}
 * @since 0.1.0
 */
public interface HttpResponse<T> {
    /** The HTTP status code. */
    int statusCode();

    /**
     * The body: for {@link BodyHandlers#ofByteArray()} the client's fixed-capacity buffer, for
     * {@link BodyHandlers#ofString()} a {@code String} of every byte received, for
     * {@link BodyHandlers#ofInputStream()} the stream the body is read from.
     */
    T body();

    /**
     * The response's headers. They are read from the client's header buffer, refilled by every request, so read them
     * before the next one; see {@link HttpHeaders} for the subset.
     */
    HttpHeaders headers();

    /** The URI the response came from: the request's, or the last one a redirect led to. */
    URI uri();

    /**
     * Chooses how the body is delivered: {@link BodyHandlers#ofByteArray()}, {@link BodyHandlers#ofString()} or
     * {@link BodyHandlers#ofInputStream()}.
     *
     * @param <T> the body type
     */
    interface BodyHandler<T> {
        private HttpResponse<T> respond(HttpClient client, int statusCode, int length, URI uri) {
            throw new UnsupportedOperationException();
        }

        private boolean receivesText() {
            return false;
        }

        private boolean streams() {
            return false;
        }
    }

    /**
     * The available {@link BodyHandler}s. Each one is created once, in its own class, so a program links only the
     * handlers it asks for: one that only reads bytes carries none of the {@code String} code.
     */
    final class BodyHandlers {
        private BodyHandlers() {}

        /** Delivers the response body as a byte array. */
        public static BodyHandler<byte[]> ofByteArray() {
            return ByteArrayHandler.INSTANCE;
        }

        /** Delivers the response body as a string. */
        public static BodyHandler<String> ofString() {
            return StringHandler.INSTANCE;
        }

        /** Delivers the response body as an input stream. */
        public static BodyHandler<InputStream> ofInputStream() {
            return InputStreamHandler.INSTANCE;
        }

        static boolean receivesText(BodyHandler<?> handler) { return handler == StringHandler.INSTANCE; }
        static boolean streams(BodyHandler<?> handler) { return handler == InputStreamHandler.INSTANCE; }

        @SuppressWarnings("unchecked")
        static <T> HttpResponse<T> respond(BodyHandler<T> handler, HttpClient client, int statusCode, int length,
                URI uri) {
            if (handler == ByteArrayHandler.INSTANCE) {
                return (HttpResponse<T>) cast(ByteArrayHandler.INSTANCE).respond(client, statusCode, length, uri);
            }
            if (handler == InputStreamHandler.INSTANCE) {
                return (HttpResponse<T>) cast(InputStreamHandler.INSTANCE).respond(client, statusCode, length, uri);
            }
            return (HttpResponse<T>) cast(StringHandler.INSTANCE).respond(client, statusCode, length, uri);
        }

        @SuppressWarnings("unchecked")
        private static <T> BoardHandler<T> cast(BodyHandler<?> handler) { return (BoardHandler<T>) handler; }

        private interface BoardHandler<T> extends BodyHandler<T> {
            HttpResponse<T> respond(HttpClient client, int statusCode, int length, URI uri);
        }

        private static final class ByteArrayHandler implements BoardHandler<byte[]> {
            static final ByteArrayHandler INSTANCE = new ByteArrayHandler();
            @Override
            public HttpResponse<byte[]> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.byteArrayResponse(statusCode, length, uri);
            }
        }

        private static final class StringHandler implements BoardHandler<String> {
            static final StringHandler INSTANCE = new StringHandler();
            @Override
            public HttpResponse<String> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.stringResponse(statusCode, uri);
            }
        }

        private static final class InputStreamHandler implements BoardHandler<InputStream> {
            static final InputStreamHandler INSTANCE = new InputStreamHandler();
            @Override
            public HttpResponse<InputStream> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.streamResponse(statusCode, uri);
            }
        }
    }
}
