package io.github.jabrena.juno.hardware.net.http;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Writes Server-Sent Events ({@code text/event-stream}) to an HTTP response body without allocating. A browser reads
 * them with {@code new EventSource(url)}. Create one writer per server worker at startup, then for each connection:
 *
 * <pre>{@code
 * exchange.getResponseHeaders().set("Content-Type", EventStreamWriter.CONTENT_TYPE);
 * exchange.sendResponseHeaders(200, 0);
 * try (OutputStream body = exchange.getResponseBody()) {
 *     events.open(body);
 *     while (true) {
 *         events.event("temperature").data(reading).send();
 *         Delay.millis(1000);
 *     }
 * } catch (IOException gone) {
 *     // The client closed the page; the worker is free again.
 * }
 * }</pre>
 *
 * <p>{@link #send()} ends the event and flushes it, so it reaches the client at once rather than when the response
 * buffer fills. A write or flush to a client that has gone throws {@link IOException}, which ends the loop. An open
 * stream holds its server worker until then, so send something (an event, or a {@link #comment} as a heartbeat) every
 * few seconds to notice a closed page quickly.
 *
 * @since 0.3.0
 */
public final class EventStreamWriter {
    /** The content type of an event stream, for the response's {@code Content-Type} header. */
    public static final String CONTENT_TYPE = "text/event-stream";

    private final byte[] digits = new byte[11];
    private @Nullable OutputStream out;

    /** A writer bound to no stream yet; {@link #open} binds it. */
    public EventStreamWriter() {
    }

    /**
     * Binds the writer to {@code body}, the response body after {@code sendResponseHeaders(200, 0)}, and flushes it so
     * the response headers reach the client now and its {@code EventSource} opens.
     */
    public EventStreamWriter open(OutputStream body) throws IOException {
        out = body;
        body.flush();
        return this;
    }

    /** The event's type, which the browser dispatches to {@code addEventListener(name, ...)}. */
    public EventStreamWriter event(String name) throws IOException {
        return field("event: ", name);
    }

    /** The event's id; a reconnecting browser sends the last one back as {@code Last-Event-ID}. */
    public EventStreamWriter id(int id) throws IOException {
        writeText("id: ");
        writeInt(id);
        return newline();
    }

    /** How long the browser waits before reconnecting after the stream drops, in milliseconds. */
    public EventStreamWriter retry(int millis) throws IOException {
        writeText("retry: ");
        writeInt(millis);
        return newline();
    }

    /** A line of the event's data; a line break in {@code text} starts another data line, as the format requires. */
    public EventStreamWriter data(String text) throws IOException {
        writeText("data: ");
        int index = 0;
        while (index < text.length()) {
            char c = text.charAt(index);
            if (c == '\n') {
                writeText("\ndata: ");
                index = index + 1;
            } else if (c == '\r') {
                index = index + 1;
            } else {
                index = writeCharAt(text, index);
            }
        }
        return newline();
    }

    /** A data line holding {@code value} in decimal. */
    public EventStreamWriter data(int value) throws IOException {
        writeText("data: ");
        writeInt(value);
        return newline();
    }

    /** A data line holding {@code bytes[offset..offset + length)}, which must be UTF-8 without line breaks. */
    public EventStreamWriter data(byte[] bytes, int offset, int length) throws IOException {
        writeText("data: ");
        stream().write(bytes, offset, length);
        return newline();
    }

    /** A comment line, which browsers ignore: a cheap heartbeat that also shows whether the client is still there. */
    public EventStreamWriter comment(String text) throws IOException {
        return field(": ", text);
    }

    /** Ends the event with a blank line and flushes it to the client. */
    public void send() throws IOException {
        OutputStream body = stream();
        body.write('\n');
        body.flush();
    }

    private EventStreamWriter field(String prefix, String value) throws IOException {
        writeText(prefix);
        int index = 0;
        while (index < value.length()) {
            char c = value.charAt(index);
            if (c == '\n' || c == '\r') {
                stream().write(' ');
                index = index + 1;
            } else {
                index = writeCharAt(value, index);
            }
        }
        return newline();
    }

    private EventStreamWriter newline() throws IOException {
        stream().write('\n');
        return this;
    }

    private void writeText(String text) throws IOException {
        OutputStream body = stream();
        int length = text.length();
        for (int index = 0; index < length; index++) {
            body.write(text.charAt(index));
        }
    }

    /** Writes the character at {@code index} as UTF-8 and returns the index after it (a surrogate pair is one). */
    private int writeCharAt(String text, int index) throws IOException {
        OutputStream body = stream();
        int c = text.charAt(index);
        if (c < 0x80) {
            body.write(c);
        } else if (c < 0x800) {
            body.write(0xC0 | (c >>> 6));
            body.write(0x80 | (c & 0x3F));
        } else if (c >= 0xD800 && c < 0xDC00 && index + 1 < text.length() && text.charAt(index + 1) >= 0xDC00
                && text.charAt(index + 1) < 0xE000) {
            int codePoint = 0x10000 + ((c - 0xD800) << 10) + (text.charAt(index + 1) - 0xDC00);
            body.write(0xF0 | (codePoint >>> 18));
            body.write(0x80 | ((codePoint >>> 12) & 0x3F));
            body.write(0x80 | ((codePoint >>> 6) & 0x3F));
            body.write(0x80 | (codePoint & 0x3F));
            return index + 2;
        } else {
            body.write(0xE0 | (c >>> 12));
            body.write(0x80 | ((c >>> 6) & 0x3F));
            body.write(0x80 | (c & 0x3F));
        }
        return index + 1;
    }

    private void writeInt(int value) throws IOException {
        // Counts down through non-positive values, so Integer.MIN_VALUE needs no wider type.
        int position = digits.length;
        int remaining = value < 0 ? value : -value;
        do {
            position = position - 1;
            digits[position] = (byte) ('0' - remaining % 10);
            remaining = remaining / 10;
        } while (remaining != 0);
        if (value < 0) {
            position = position - 1;
            digits[position] = '-';
        }
        stream().write(digits, position, digits.length - position);
    }

    private OutputStream stream() {
        OutputStream body = out;
        if (body == null) {
            throw new IllegalStateException("open the writer on a response body first");
        }
        return body;
    }
}
