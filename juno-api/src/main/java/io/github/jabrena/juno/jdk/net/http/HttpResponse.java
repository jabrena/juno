package io.github.jabrena.juno.jdk.net.http;

import io.github.jabrena.juno.jdk.net.URI;
import org.jspecify.annotations.Nullable;

/**
 * The board-side {@code java.net.http.HttpResponse}: the status code and body of the last request a client sent. See
 * the package description for the subset.
 *
 * @param <T> the body type: {@code byte[]} or {@code String}
 */
public interface HttpResponse<T> {
    /** The HTTP status code. */
    int statusCode();

    /**
     * The body: for {@link BodyHandlers#ofByteArray()} the client's fixed-capacity buffer, for
     * {@link BodyHandlers#ofString()} a {@code String} of every byte received.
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
     * Chooses how the body is delivered: {@link BodyHandlers#ofByteArray()} or {@link BodyHandlers#ofString()}.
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
         * Board-side only: the caller's own buffer the body is received into, or {@code null} for the client's fixed
         * one. A program never calls this.
         */
        default byte @Nullable [] buffer() {
            return null;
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
         * Not in the JDK: delivers the body into {@code buffer}, the caller's own, rather than the client's
         * {@link HttpClient#BODY_CAPACITY}-byte one, so a program can receive a large binary body (one
         * {@code Range} of a file, say) without a {@code String}'s NUL limit. A longer body is truncated to the
         * buffer; {@link IntoBuffer#length()} tells how many bytes arrived, and bytes past them keep what was there.
         * The handler owns one response, refilled by every request it is given to, so create it once, at startup.
         */
        public static IntoBuffer ofByteArray(byte[] buffer) {
            return new IntoBuffer(buffer);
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

        /**
         * {@link #ofByteArray(byte[])}: the body in the caller's buffer, with the count of bytes received. Not in the
         * JDK.
         */
        public static final class IntoBuffer implements BodyHandler<byte[]> {
            private final HttpClient.ByteArrayResponse response;
            private final byte[] buffer;
            private int length;

            IntoBuffer(byte[] buffer) {
                this.buffer = buffer;
                this.response = new HttpClient.ByteArrayResponse(buffer, null);
            }

            /** How many body bytes the last request received into the buffer, at most its length. */
            public int length() {
                return length;
            }

            @Override
            public HttpResponse<byte[]> respond(HttpClient client, int statusCode, int length, URI uri) {
                this.length = Math.min(length, buffer.length);
                return client.bufferResponse(response, statusCode, uri);
            }

            @Override
            public boolean receivesText() {
                return false;
            }

            @Override
            public byte[] buffer() {
                return buffer;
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
