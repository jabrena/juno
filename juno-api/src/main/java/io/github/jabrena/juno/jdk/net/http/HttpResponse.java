package io.github.jabrena.juno.jdk.net.http;

import io.github.jabrena.juno.jdk.net.URI;

import java.io.InputStream;

/**
 * The board-side {@code java.net.http.HttpResponse}: the status code and body of the last request a client sent. See
 * the package description for the subset.
 *
 * @param <T> the body type: {@code byte[]}, {@code String} or {@code InputStream}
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
    }

    /**
     * The available {@link BodyHandler}s. Each one is created once, in its own class, so a program links only the
     * handlers it asks for: one that only reads bytes carries none of the {@code String} code.
     */
    final class BodyHandlers {
        private BodyHandlers() {}

        public static BodyHandler<byte[]> ofByteArray() {
            return BYTE_ARRAY;
        }

        public static BodyHandler<String> ofString() {
            return STRING;
        }

        public static BodyHandler<InputStream> ofInputStream() {
            return INPUT_STREAM;
        }

        static final BodyHandler<byte[]> BYTE_ARRAY = new ByteArrayHandler();
        static final BodyHandler<String> STRING = new StringHandler();
        static final BodyHandler<InputStream> INPUT_STREAM = new InputStreamHandler();

        static boolean receivesText(BodyHandler<?> handler) { return handler == STRING; }

        static boolean streams(BodyHandler<?> handler) { return handler == INPUT_STREAM; }

        @SuppressWarnings("unchecked")
        static <T> HttpResponse<T> respond(BodyHandler<T> handler, HttpClient client, int statusCode, int length,
                URI uri) {
            if (handler == BYTE_ARRAY) return (HttpResponse<T>) cast(BYTE_ARRAY).respond(client, statusCode, length, uri);
            if (handler == INPUT_STREAM) return (HttpResponse<T>) cast(INPUT_STREAM).respond(client, statusCode, length, uri);
            return (HttpResponse<T>) cast(STRING).respond(client, statusCode, length, uri);
        }

        @SuppressWarnings("unchecked")
        private static <T> BoardHandler<T> cast(BodyHandler<?> handler) { return (BoardHandler<T>) handler; }

        private interface BoardHandler<T> extends BodyHandler<T> {
            HttpResponse<T> respond(HttpClient client, int statusCode, int length, URI uri);
        }

        private static final class ByteArrayHandler implements BoardHandler<byte[]> {
            @Override
            public HttpResponse<byte[]> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.byteArrayResponse(statusCode, length, uri);
            }
        }

        private static final class StringHandler implements BoardHandler<String> {
            @Override
            public HttpResponse<String> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.stringResponse(statusCode, uri);
            }
        }

        private static final class InputStreamHandler implements BoardHandler<InputStream> {
            @Override
            public HttpResponse<InputStream> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.streamResponse(statusCode, uri);
            }
        }
    }
}
