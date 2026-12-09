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
            return HttpResponseSupport.BYTE_ARRAY;
        }

        public static BodyHandler<String> ofString() {
            return HttpResponseSupport.STRING;
        }

        public static BodyHandler<InputStream> ofInputStream() {
            return HttpResponseSupport.INPUT_STREAM;
        }
    }
}
