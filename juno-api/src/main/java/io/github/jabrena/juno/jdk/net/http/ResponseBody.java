package io.github.jabrena.juno.jdk.net.http;

import java.io.InputStream;

/**
 * The body of the response a {@link HttpResponse.BodyHandlers#ofInputStream()} request left open, registered with the
 * board's HTTP transport by each such request: its reads take the body's bytes from the connection, and closing it
 * closes the connection. On the JVM, where no request is sent, it is empty.
 *
 * @since 0.3.0
 */
final class ResponseBody extends InputStream {
    @Override
    public int read() {
        return -1;
    }
}
