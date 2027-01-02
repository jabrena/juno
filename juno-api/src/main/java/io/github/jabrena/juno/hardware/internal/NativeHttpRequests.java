package io.github.jabrena.juno.hardware.internal;

import org.jspecify.annotations.Nullable;

import java.io.InputStream;

/**
 * The board's HTTP and HTTPS requests behind the board-side {@code java.net.http} client. The request target
 * ({@code path?query}) is a {@code String}, so its length is limited only by the arena. Each method is a compiler
 * intrinsic with no body on the JVM; a program sends requests with {@code java.net.http.HttpClient} instead.
 *
 * @since 0.1.0
 */
public final class NativeHttpRequests {

    private NativeHttpRequests() {
    }

    /**
     * Sets how long every later request waits, in milliseconds: on ESP32 boards to connect and then again for the
     * response, elsewhere for the response only. A value of {@code 0} or less is ignored; the default is 5000.
     */
    public static native void setTimeout(int millis);

    /**
     * Sends a plain-HTTP request for {@code target} to {@code host:port} and returns how many body bytes it wrote
     * into {@code bodyBuffer}, or {@code -1} when it could not be sent. The first {@code requestHeadersLength} bytes of
     * {@code requestHeadersBuffer} are complete header lines, each ending in {@code \r\n}; a negative
     * {@code requestBodyLength} sends no body. {@code statusAndHeadersLength} receives the status at index 0 and the
     * header bytes written into {@code headersBuffer} at index 1.
     */
    public static native int requestHttp(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] bodyBuffer, int bodyBufferLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /**
     * Sends a plain-HTTP request as {@link #requestHttp} does, but returns the body as a {@code String} of exactly
     * the bytes received, with no size limit but the arena's: a body with a {@code Content-Length} is allocated once,
     * at that size, one without it grows as it arrives. Returns {@code null} when the request could not be sent, or
     * when the body did not fit in the arena, in which case {@code statusAndHeadersLength[2]} is {@code 1}; so that
     * array has three elements. The body is not decoded: a {@code NUL} byte in it ends the {@code String}.
     */
    public static native @Nullable String requestHttpForText(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /** The HTTPS counterpart of {@link #requestHttpForText}. */
    public static native @Nullable String requestHttpsForText(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /**
     * Makes later HTTPS requests trust only the certificates in {@code pem}, a PEM chain {@code length} characters
     * long, or, when it is {@code null}, the board's own trust again. The board keeps a pointer to {@code pem}, so it
     * must stay reachable while it is in use. Returns {@code false} when the board cannot take trust anchors at
     * runtime: the ESP32 boards, UNO R4 WiFi and Raspberry Pi Pico 2 W can.
     */
    public static native boolean setTrustedCertificate(@Nullable String pem, int length);

    /**
     * Sets the optional primary and backup base64 SHA-256 SPKI pins for later HTTPS requests. Passing two null values
     * clears pinning. The native runtime keeps references to the strings, so they must remain reachable while used.
     */
    public static native boolean setSpkiPins(@Nullable String primary, int primaryLength,
            @Nullable String backup, int backupLength);

    /** The HTTPS counterpart of {@link #requestHttp}. */
    public static native int requestHttps(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] bodyBuffer, int bodyBufferLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /**
     * Sends a plain-HTTP request as {@link #requestHttp} does, but stops at the start of the body: the connection
     * stays open, and the body is read through the {@code InputStream} given to {@link #registerResponseStream}, until
     * it ends or the stream is closed. Returns the body's {@code Content-Length}, {@code -1} when it is not known up
     * front (a chunked body, or one that ends when the server closes), or {@code -2} when the request could not be
     * sent. The board keeps one such connection: a later call closes the one still open.
     */
    public static native int openHttp(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /** The HTTPS counterpart of {@link #openHttp}. */
    public static native int openHttps(String host, int port, String method, String target,
            byte[] requestHeadersBuffer, int requestHeadersLength,
            byte[] requestBodyBuffer, int requestBodyLength,
            byte[] headersBuffer, int headersBufferLength,
            int[] statusAndHeadersLength);

    /**
     * Makes {@code stream} the board-side {@code InputStream} of the body {@link #openHttp} or {@link #openHttps}
     * left open: its reads take the body's bytes from the connection, and closing it closes the connection. Called
     * before each such request, with the one stream a program reuses: registering it again only replaces its hooks.
     */
    public static native void registerResponseStream(InputStream stream);
}
