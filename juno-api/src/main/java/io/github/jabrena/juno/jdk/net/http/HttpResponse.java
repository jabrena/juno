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
        /**
         * Board-side only: the response for the request {@code client} has just received from {@code uri}, with
         * {@code statusCode} and {@code length} body bytes in the client's buffer. The JDK's handler builds a
         * subscriber instead; a program never calls this.
         */
        HttpResponse<T> respond(HttpClient client, int statusCode, int length, URI uri);

        /**
         * Board-side only: whether the client receives the body as a {@code String} sized to it, rather than into
         * its fixed byte buffer. A program never calls this.
         */
        boolean receivesText();

        /**
         * Board-side only: whether the client leaves the body on the connection, to be read through a stream, rather
         * than receiving it before {@code send} returns. A program never calls this.
         */
        default boolean streams() {
            return false;
        }
    }

    /**
     * The available {@link BodyHandler}s. Each one is created once, in its own class, so a program links only the
     * handlers it asks for: one that only reads bytes carries none of the {@code String} code.
     */
    final class BodyHandlers {
        private BodyHandlers() {
        }

        /** Delivers the body as bytes. Returns the same handler every time, so calling it in a loop allocates nothing. */
        public static BodyHandler<byte[]> ofByteArray() {
            return ByteArrayHandler.INSTANCE;
        }

        /**
         * Delivers the body as a {@code String} of every byte received, so {@code body().length()} is the size
         * received, with no limit but the free memory. A body with a {@code Content-Length} is allocated once, at
         * that size; one without it (a chunked body) grows as it arrives. A body that does not fit in the free memory
         * fails the request with an {@code IOException} rather than stopping the program. The bytes are not decoded:
         * a runtime {@code String} holds bytes, so UTF-8 text stays UTF-8, and a {@code NUL} byte ends it. Returns the
         * same handler every time; each response allocates its {@code String}.
         */
        public static BodyHandler<String> ofString() {
            return StringHandler.INSTANCE;
        }

        /**
         * Delivers the body as an {@code InputStream} read from the connection, so a body of any size can be read
         * into the program's own buffer, a piece at a time, with {@code read(buffer, offset, length)}. The response
         * and its stream are the client's own, reused by every such request, so this path allocates nothing per
         * request. The board keeps one such connection open: read the body, then close the stream (a
         * {@code try}-with-resources statement does), before the next {@code ofInputStream()} request, which closes it
         * otherwise. Returns the same handler every time.
         */
        public static BodyHandler<InputStream> ofInputStream() {
            return InputStreamHandler.INSTANCE;
        }

        /** {@link #ofByteArray()}: the client's own reused response. */
        private static final class ByteArrayHandler implements BodyHandler<byte[]> {
            static final ByteArrayHandler INSTANCE = new ByteArrayHandler();

            @Override
            public HttpResponse<byte[]> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.byteArrayResponse(statusCode, length, uri);
            }

            @Override
            public boolean receivesText() {
                return false;
            }
        }

        /** {@link #ofInputStream()}: the client's own reused response over the board's one open body. */
        private static final class InputStreamHandler implements BodyHandler<InputStream> {
            static final InputStreamHandler INSTANCE = new InputStreamHandler();

            @Override
            public HttpResponse<InputStream> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.streamResponse(statusCode, uri);
            }

            @Override
            public boolean receivesText() {
                return false;
            }

            @Override
            public boolean streams() {
                return true;
            }
        }

        /** {@link #ofString()}: a new response holding the body as a {@code String}. */
        private static final class StringHandler implements BodyHandler<String> {
            static final StringHandler INSTANCE = new StringHandler();

            @Override
            public HttpResponse<String> respond(HttpClient client, int statusCode, int length, URI uri) {
                return client.stringResponse(statusCode, uri);
            }

            @Override
            public boolean receivesText() {
                return true;
            }
        }
    }
}
