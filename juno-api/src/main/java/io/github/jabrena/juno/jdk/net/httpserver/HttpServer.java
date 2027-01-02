package io.github.jabrena.juno.jdk.net.httpserver;

import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
import io.github.jabrena.juno.jdk.net.InetSocketAddress;
import io.github.jabrena.juno.util.Delay;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * A bounded-worker subset of the JDK {@code HttpServer}, dispatched cooperatively by worker loops.
 * Large response byte-array writes use the transport's bulk path, which can bypass the response staging buffer.
 * Context handlers and the exchange are allocated when the server is configured; request polling reuses its body
 * buffer and exchange object.
 *
 * @since 0.1.0
 */
public class HttpServer {
    static final int DEFAULT_BODY_CAPACITY = 512;
    static final int DEFAULT_BACKLOG = 4;
    static final int MAX_WORKERS = 2;

    static native void registerResponseStream(OutputStream stream);

    static native void beginResponse(int status, String contentType, int length);

    static native void registerRequestStream(InputStream stream, byte[] buffer);

    static native int requestHeader(String name, byte[] buffer, int bufferLength);

    static native void writeResponseByte(int value);

    /** The port the server listens on. */
    protected final int port;
    /** How many pending connections the listener queues; the board transport clamps it to its supported limit. */
    protected final int backlog;
    private final int bodyCapacity;
    private final HttpExchange[] exchanges;
    private @Nullable HttpContext contexts = null;
    /** Whether {@link #start()} has run. */
    protected volatile boolean started;
    /** Whether {@link #stop(int)} has run; as in the JDK, a stopped server cannot start again. */
    private volatile boolean stopped;

    /** A server for {@code port} whose request bodies are read into {@code bodyCapacity} bytes. */
    protected HttpServer(int port, int bodyCapacity, int backlog) {
        this.port = port;
        this.bodyCapacity = bodyCapacity;
        this.backlog = backlog;
        exchanges = new HttpExchange[MAX_WORKERS];
        for (int index = 0; index < exchanges.length; index++) {
            exchanges[index] = new HttpExchange(new byte[DEFAULT_BODY_CAPACITY]);
        }
    }

    /** JDK-shaped listener factory; this board implementation binds the selected board's Wi-Fi interface. */
    public static HttpServer create(InetSocketAddress address, int backlog) {
        return new HttpServer(address.getPort(), DEFAULT_BODY_CAPACITY, normalizeBacklog(backlog));
    }

    static int normalizeBacklog(int backlog) {
        if (backlog < 0) throw new IllegalArgumentException("backlog must not be negative");
        return backlog == 0 ? DEFAULT_BACKLOG : backlog;
    }

    /** Registers a path-prefix handler before {@link #start()}. */
    public HttpContext createContext(String path, HttpHandler handler) {
        if (started) throw new IllegalStateException("server already started");
        HttpContext context = new HttpContext(path, handler, null);
        insertContext(context);
        return context;
    }

    /** Keeps the most specific prefixes first so dispatch can stop after the first match. */
    private void insertContext(HttpContext context) {
        contexts = insertOrdered(contexts, context);
    }

    static HttpContext insertOrdered(@Nullable HttpContext first, HttpContext context) {
        if (first == null) {
            return context;
        }
        if (context.path().length() >= first.path().length()) {
            context.next(first);
            return context;
        }
        HttpContext previous = first;
        @Nullable HttpContext next = first.next();
        while (next != null && next.path().length() > context.path().length()) {
            previous = next;
            next = next.next();
        }
        context.next(next);
        previous.next(context);
        return first;
    }

    /** Starts the plain HTTP listener on the board's Wi-Fi interface. */
    public void start() {
        if (started || stopped) throw new IllegalStateException("server already started");
        NativeHttpServer.begin(port, backlog);
        startDispatchLoop();
    }

    /**
     * Stops the server: the port refuses new connections, and the exchanges being handled have up to {@code delay}
     * seconds to finish before this returns. The threads that served requests end by themselves, each closing the
     * connection it still holds.
     */
    public void stop(int delay) {
        if (delay < 0) throw new IllegalArgumentException("negative 'delay' parameter");
        boolean listening = started;
        stopped = true;
        started = false;
        if (!listening) return;
        NativeHttpServer.end();
        for (int waited = 0; waited / 1000 < delay && handling(); waited += 10) {
            Delay.millis(10);
        }
    }

    private boolean handling() {
        for (HttpExchange exchange : exchanges) {
            if (exchange.handling()) return true;
        }
        return false;
    }

    /** Starts the virtual thread that accepts requests and calls the matching handler. */
    protected final void startDispatchLoop() {
        if (started || stopped) throw new IllegalStateException("server already started");
        started = true;
        for (HttpExchange exchange : exchanges) Thread.startVirtualThread(() -> serve(exchange));
    }

    /**
     * Serves requests for as long as the server runs. A handler's {@code IOException}, such as a write to a client that
     * has hung up, ends only that worker's exchange; the bounded worker pool then accepts the next request.
     */
    private void serve(HttpExchange exchange) {
        while (started) {
            try {
                if (!handleNext(exchange)) {
                    Delay.millis(10);
                }
            } catch (IOException exception) {
                abandon(exchange);
                Delay.millis(10);
            }
        }
        NativeHttpServer.disconnect();
    }

    private void abandon(HttpExchange exchange) {
        try {
            exchange.getResponseBody().close();
        } catch (IOException ignored) {
            // The connection is already gone; closing only releases it.
        }
    }

    /** Polls once and synchronously invokes the best matching handler, if a request is waiting. */
    private boolean handleNext(HttpExchange exchange) throws IOException {
        int length = NativeHttpServer.accept(exchange.requestBuffer(), bodyCapacity);
        if (length < 0) return false;
        exchange.handling(true);
        try {
            dispatch(exchange);
        } finally {
            exchange.handling(false);
        }
        return true;
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        String path = NativeHttpServer.path();
        HttpContext match = matchingContext(contexts, path);
        if (match == null) {
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(404, 9);
            OutputStream body = exchange.getResponseBody();
            String notFound = "not found";
            for (int index = 0; index < notFound.length(); index++) {
                body.write(notFound.charAt(index));
            }
            body.close();
        } else {
            match.handler().handle(exchange);
        }
    }

    /**
     * The first context, most specific first, whose prefix starts {@code path}. The path's length is taken
     * once per request rather than once per context.
     */
    static @Nullable HttpContext matchingContext(@Nullable HttpContext first, String path) {
        int length = path.length();
        for (HttpContext context = first; context != null; context = context.next()) {
            if (context.matches(path, length)) return context;
        }
        return null;
    }
}
