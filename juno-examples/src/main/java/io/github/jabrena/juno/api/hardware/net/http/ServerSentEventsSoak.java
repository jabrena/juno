package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.http.EventStreamWriter;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_OK;
import static java.net.HttpURLConnection.HTTP_UNAVAILABLE;

/**
 * A board test for clients that hang up on a Server-Sent Events stream. The main thread runs a busy loop, like a game,
 * while the server's two workers answer {@code GET /events}, a stream that sends an event of about 800 bytes, written
 * one byte at a time, every 400 ms, and {@code GET /state}, the same JSON as one response. One stream is served at a
 * time; a second one is answered with 503 until the first client has gone.
 *
 * <p>A soak test opens {@code /events}, hangs up after one to five seconds, asks for {@code /state}, and repeats. The
 * board passes when every {@code /state} answers 200 and {@code /events} is accepted again within about half a second
 * of the previous client leaving. The main loop prints the address, its progress and the closed-stream count every five seconds.
 * Credentials come from {@code wifi.ssid} and {@code wifi.password} in the board's secret store.
 *
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.net.http.ServerSentEventsSoak -Djuno.board=arduino-nano-esp32
 * }</pre>
 *
 * @since 0.3.0
 */
@Board({ArduinoNanoEsp32Board.class, LilygoTDisplayS3Board.class, M5StackCardputerBoard.class, M5StackChainCaptainBoard.class})
public final class ServerSentEventsSoak {
    private static final int HTTP_PORT = 80;
    private static final int JOIN_ATTEMPTS = 30;
    private static final int EVENT_PERIOD_MS = 400;
    private static final int REPORT_PERIOD_MS = 5000;
    private static final int STATE_ENTRIES = 48;

    private static final EventStreamWriter EVENTS = new EventStreamWriter();
    private static final int[] STATE = new int[STATE_ENTRIES];
    private static final int[] ADDRESS = new int[4];

    private static volatile boolean streaming;
    private static volatile int streamsClosed;
    private static volatile int stateRequests;
    private static volatile int frames;

    private ServerSentEventsSoak() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Wifi wifi = MCU.getWifi();
        if (!join(wifi, MCU.getSecretStore())) {
            return;
        }
        wifi.localIP(ADDRESS);

        HttpServer server = HttpServer.create(new InetSocketAddress(HTTP_PORT), 4);
        server.createContext("/events", ServerSentEventsSoak::events);
        server.createContext("/state", ServerSentEventsSoak::state);
        server.start();
        busyLoop();
    }

    private static boolean join(Wifi wifi, SecretStore store) {
        String ssid = store.getString("wifi.ssid");
        if (ssid == null) {
            Serial.println("SSE soak: no wifi.ssid in the secret store");
            return false;
        }
        String password = store.getString("wifi.password");
        wifi.begin(ssid, password == null ? "" : password);
        for (int attempt = 0; attempt < JOIN_ATTEMPTS && wifi.status() != Wifi.STATUS_CONNECTED; attempt++) {
            Delay.millis(500);
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            Serial.println("SSE soak: could not join " + ssid);
            return false;
        }
        return true;
    }

    /** Updates the state as fast as it can, like a game loop, and reports every few seconds. */
    private static void busyLoop() {
        Clock clock = MCU.getClock();
        int nextReport = clock.millis() + REPORT_PERIOD_MS;
        while (true) {
            for (int index = 0; index < STATE_ENTRIES; index++) {
                STATE[index] = STATE[index] * 31 + index + frames;
            }
            frames = frames + 1;
            int now = clock.millis();
            if (now - nextReport >= 0) {
                Serial.print("SSE soak: http://");
                for (int part = 0; part < ADDRESS.length; part++) {
                    if (part > 0) {
                        Serial.print(".");
                    }
                    Serial.print(ADDRESS[part]);
                }
                Serial.print("/events, uptime ");
                Serial.print(now / 1000);
                Serial.print(" s, frames ");
                Serial.print(frames);
                Serial.print(", streams closed ");
                Serial.print(streamsClosed);
                Serial.print(", state requests ");
                Serial.println(stateRequests);
                nextReport = now + REPORT_PERIOD_MS;
            }
            if (frames % 64 == 0) {
                Delay.millis(1);
            }
        }
    }

    /** {@code GET /events}: one stream at a time, until the client goes. */
    private static void events(HttpExchange exchange) throws IOException {
        if (streaming) {
            exchange.sendResponseHeaders(HTTP_UNAVAILABLE, -1);
            exchange.getResponseBody().close();
            return;
        }
        streaming = true;
        exchange.getResponseHeaders().set("Content-Type", EventStreamWriter.CONTENT_TYPE);
        exchange.sendResponseHeaders(HTTP_OK, 0);
        try (OutputStream output = exchange.getResponseBody()) {
            EVENTS.open(output).retry(2000);
            while (true) {
                EVENTS.event("state");
                write(output, "data: ");
                writeState(output);
                output.write('\n');
                EVENTS.send();
                Delay.millis(EVENT_PERIOD_MS);
            }
        } catch (IOException gone) {
            streamsClosed = streamsClosed + 1;
        } finally {
            streaming = false;
        }
    }

    /** {@code GET /state}: the same JSON, once. */
    private static void state(HttpExchange exchange) throws IOException {
        stateRequests = stateRequests + 1;
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(HTTP_OK, 0);
        try (OutputStream output = exchange.getResponseBody()) {
            writeState(output);
        }
    }

    /** About 800 bytes of JSON, one byte at a time. */
    private static void writeState(OutputStream output) throws IOException {
        write(output, "{\"frame\":");
        writeInt(output, frames);
        write(output, ",\"values\":[");
        for (int index = 0; index < STATE_ENTRIES; index++) {
            if (index > 0) {
                output.write(',');
            }
            writeInt(output, STATE[index] & 0x7fffffff);
        }
        write(output, "]}");
    }

    private static void write(OutputStream output, String text) throws IOException {
        for (int index = 0; index < text.length(); index++) {
            output.write(text.charAt(index));
        }
    }

    private static void writeInt(OutputStream output, int value) throws IOException {
        int divisor = 1;
        while (value / divisor >= 10) {
            divisor = divisor * 10;
        }
        for (; divisor > 0; divisor = divisor / 10) {
            output.write('0' + value / divisor % 10);
        }
    }
}
