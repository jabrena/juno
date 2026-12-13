package io.github.jabrena.juno.hardware.net.http;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Server-Sent Events writer")
class EventStreamWriterTest {

    /** A response body that records its bytes and counts flushes. */
    private static final class RecordingBody extends ByteArrayOutputStream {
        int flushes;

        @Override
        public void flush() {
            flushes++;
        }

        String text() {
            return toString(StandardCharsets.UTF_8);
        }
    }

    /** Takes bytes and drops them, so measuring a writer counts only the writer's own allocations. */
    private static final class DiscardingBody extends OutputStream {
        long bytes;

        @Override
        public void write(int value) {
            bytes++;
        }

        @Override
        public void write(byte[] buffer, int offset, int length) {
            bytes += length;
        }
    }

    @Test
    @DisplayName("Opening flushes the body so the response headers reach the browser at once")
    void shouldFlushWhenOpened() throws IOException {
        // Given
        RecordingBody body = new RecordingBody();

        // When
        new EventStreamWriter().open(body);

        // Then
        assertThat(body.flushes).isEqualTo(1);
        assertThat(body.size()).isZero();
    }

    @Test
    @DisplayName("Writes an event's fields, ends it with a blank line and flushes it")
    void shouldWriteAndFlushAnEvent() throws IOException {
        // Given
        RecordingBody body = new RecordingBody();
        EventStreamWriter events = new EventStreamWriter().open(body);

        // When
        events.event("battery").id(7).retry(3000).data(87).send();

        // Then
        assertThat(body.text()).isEqualTo("event: battery\nid: 7\nretry: 3000\ndata: 87\n\n");
        assertThat(body.flushes).isEqualTo(2);
    }

    @Test
    @DisplayName("Splits multi-line text into data lines and keeps line breaks out of names and comments")
    void shouldKeepLineBreaksOutOfTheFraming() throws IOException {
        // Given
        RecordingBody body = new RecordingBody();
        EventStreamWriter events = new EventStreamWriter().open(body);

        // When
        events.event("a\nb").comment("x\r\ny").data("one\r\ntwo\nthree").send();

        // Then
        assertThat(body.text()).isEqualTo("event: a b\n: x  y\ndata: one\ndata: two\ndata: three\n\n");
    }

    @Test
    @DisplayName("Encodes text as UTF-8, surrogate pairs included")
    void shouldEncodeUtf8() throws IOException {
        // Given
        RecordingBody body = new RecordingBody();
        EventStreamWriter events = new EventStreamWriter().open(body);

        // When
        events.data("Año — 🤖").send();

        // Then
        assertThat(body.text()).isEqualTo("data: Año — 🤖\n\n");
    }

    @Test
    @DisplayName("Writes integers in decimal, the extremes included, and raw UTF-8 bytes as data")
    void shouldWriteIntegersAndBytes() throws IOException {
        // Given
        RecordingBody body = new RecordingBody();
        EventStreamWriter events = new EventStreamWriter().open(body);
        byte[] bytes = "xx42yy".getBytes(StandardCharsets.UTF_8);

        // When
        events.data(0).data(-15).data(Integer.MIN_VALUE).data(Integer.MAX_VALUE).data(bytes, 2, 2).send();

        // Then
        assertThat(body.text()).isEqualTo("data: 0\ndata: -15\ndata: -2147483648\ndata: 2147483647\ndata: 42\n\n");
    }

    @Test
    @DisplayName("Refuses to write before it is opened on a response body")
    void shouldRefuseToWriteBeforeOpening() {
        assertThatThrownBy(() -> new EventStreamWriter().data(1))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Lets a failed flush end the handler's loop")
    void shouldPropagateAFailedFlush() throws IOException {
        // Given
        OutputStream gone = new OutputStream() {
            private boolean opened;

            @Override
            public void write(int value) {
            }

            @Override
            public void flush() throws IOException {
                if (opened) {
                    throw new IOException("The client closed the connection");
                }
                opened = true;
            }
        };
        EventStreamWriter events = new EventStreamWriter().open(gone);

        // When & Then
        assertThatThrownBy(() -> events.data(1).send()).isInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("Sends events without allocating")
    void shouldSendEventsWithoutAllocating() throws IOException {
        // Given
        DiscardingBody body = new DiscardingBody();
        EventStreamWriter events = new EventStreamWriter().open(body);
        sendEvents(events, 2_000, false);

        // When
        long allocated = allocatedBy(() -> sendEvents(events, 20_000, false));
        long leaking = allocatedBy(() -> sendEvents(events, 20_000, true));

        // Then
        assertThat(allocated).as("bytes allocated for 20,000 events").isLessThan(1024);
        assertThat(leaking).as("the measurement notices one small allocation per event").isGreaterThan(100_000);
        assertThat(body.bytes).isPositive();
    }

    private interface Measured {
        void run() throws IOException;
    }

    private static long allocatedBy(Measured work) throws IOException {
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long threadId = Thread.currentThread().threadId();
        long before = threads.getThreadAllocatedBytes(threadId);
        work.run();
        return threads.getThreadAllocatedBytes(threadId) - before;
    }

    private static Object sink;

    private static void sendEvents(EventStreamWriter events, int count, boolean leak) throws IOException {
        for (int index = 0; index < count; index++) {
            events.event("reading").id(index).data(index * 31).data("Cardputer").comment("ok").send();
            if (leak) {
                sink = new byte[8];
            }
        }
    }
}
