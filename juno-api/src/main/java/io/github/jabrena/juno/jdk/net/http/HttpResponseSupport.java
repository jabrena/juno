package io.github.jabrena.juno.jdk.net.http;

import io.github.jabrena.juno.jdk.net.URI;

import java.io.InputStream;

/** Package-private board dispatch for the JDK-shaped {@link HttpResponse}. */
final class HttpResponseSupport {
    static final HttpResponse.BodyHandler<byte[]> BYTE_ARRAY = new ByteArrayHandler();
    static final HttpResponse.BodyHandler<String> STRING = new StringHandler();
    static final HttpResponse.BodyHandler<InputStream> INPUT_STREAM = new InputStreamHandler();

    private HttpResponseSupport() {}

    static boolean receivesText(HttpResponse.BodyHandler<?> handler) {
        return handler == STRING;
    }

    static boolean streams(HttpResponse.BodyHandler<?> handler) {
        return handler == INPUT_STREAM;
    }

    @SuppressWarnings("unchecked")
    static <T> HttpResponse<T> respond(HttpResponse.BodyHandler<T> handler, HttpClient client, int statusCode,
            int length, URI uri) {
        if (handler == BYTE_ARRAY) {
            return (HttpResponse<T>) cast(BYTE_ARRAY).respond(client, statusCode, length, uri);
        }
        if (handler == INPUT_STREAM) {
            return (HttpResponse<T>) cast(INPUT_STREAM).respond(client, statusCode, length, uri);
        }
        return (HttpResponse<T>) cast(STRING).respond(client, statusCode, length, uri);
    }

    @SuppressWarnings("unchecked")
    private static <T> BoardHandler<T> cast(HttpResponse.BodyHandler<?> handler) {
        return (BoardHandler<T>) handler;
    }

    private interface BoardHandler<T> extends HttpResponse.BodyHandler<T> {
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
