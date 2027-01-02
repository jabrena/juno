package io.github.jabrena.juno.jdk.net.http;

import io.github.jabrena.juno.jdk.net.URI;

import java.io.InputStream;

/**
 * Package-private board dispatch for the JDK-shaped {@link HttpResponse}.
 *
 * @since 0.3.0
 */
final class HttpResponseSupport {
    static final HttpResponse.BodyHandler<byte[]> BYTE_ARRAY = HttpResponse.BodyHandlers.ofByteArray();
    static final HttpResponse.BodyHandler<String> STRING = HttpResponse.BodyHandlers.ofString();
    static final HttpResponse.BodyHandler<InputStream> INPUT_STREAM = HttpResponse.BodyHandlers.ofInputStream();

    private HttpResponseSupport() {}

    static boolean receivesText(HttpResponse.BodyHandler<?> handler) {
        return handler == STRING;
    }

    static boolean streams(HttpResponse.BodyHandler<?> handler) {
        return handler == INPUT_STREAM;
    }

    static <T> HttpResponse<T> respond(HttpResponse.BodyHandler<T> handler, HttpClient client, int statusCode,
            int length, URI uri) {
        return HttpResponse.BodyHandlers.respond(handler, client, statusCode, length, uri);
    }
}
