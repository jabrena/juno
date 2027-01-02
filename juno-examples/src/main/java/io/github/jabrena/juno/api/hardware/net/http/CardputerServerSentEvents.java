package io.github.jabrena.juno.api.hardware.net.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;
import io.github.jabrena.juno.hardware.memory.BoardMemory;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.http.EventStreamWriter;
import io.github.jabrena.juno.hardware.power.Battery;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_OK;
import static java.net.HttpURLConnection.HTTP_UNAVAILABLE;

/**
 * Server-Sent Events from the M5Stack Cardputer. It joins the Wi-Fi network stored as {@code wifi.ssid} and
 * {@code wifi.password} in the secret store (for example by {@code CardputerWifiQrProvisioning}), then serves a page
 * at {@code /} whose {@code EventSource} reads {@code /events}: the uptime and battery level every second, and every
 * key typed on the Cardputer's keyboard as it happens.
 *
 * <p>Events are written with {@link EventStreamWriter} and leave the board on each {@code send()}; the stream allocates
 * nothing per event. An open stream holds one of the server's two workers, so this example serves one stream at a time
 * and answers a second one with 503, keeping the other worker free for the page.
 *
 * <p>The example measures both claims on the board itself. While a stream is open it sends a {@code memory} event every
 * second with the bytes the whole program has allocated since the stream's headers and first event went out
 * ({@link BoardMemory#arenaAllocatedBytes()}), which stays at 0; each time a browser leaves it collects and records the
 * bytes still live ({@link BoardMemory#arenaLiveBytes()}), which come back to the same value after every stream instead
 * of climbing. Both readings go to the serial monitor too, and the live bytes to the display and the next stream.
 *
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.net.http.CardputerServerSentEvents -Djuno.board=m5stack-cardputer
 * }</pre>
 * Then open the address shown on the display in a browser and type on the Cardputer.
 *
 * @since 0.3.0
 */
@Board(M5StackCardputerBoard.class)
public final class CardputerServerSentEvents {
    private static final int HTTP_PORT = 80;
    private static final int JOIN_ATTEMPTS = 30;
    private static final int STATUS_PERIOD_MS = 1000;
    private static final int POLL_MS = 20;
    private static final int KEY_RING = 16;
    private static final int REPORT_PERIOD_S = 10;

    private static final byte[] RESOURCE_BUFFER = new byte[512];
    private static final EventStreamWriter EVENTS = new EventStreamWriter();

    /** Keys typed on the keyboard, written by the main loop and read by the stream; {@link #keysTyped} counts them. */
    private static final int[] KEYS = new int[KEY_RING];
    private static volatile int keysTyped;
    private static volatile int openStreams;
    /** Live bytes with the server idle before the first stream, and after the most recent stream closed. */
    private static volatile int liveAtStart;
    private static volatile int liveAfterLastStream = -1;
    private static volatile int streamsClosed;

    private CardputerServerSentEvents() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        Display display = MCU.getDisplay();
        Wifi wifi = MCU.getWifi();
        int[] address = new int[4];

        if (!join(display, wifi, MCU.getSecretStore())) {
            return;
        }
        wifi.localIP(address);
        String ip = address[0] + "." + address[1] + "." + address[2] + "." + address[3];
        String url = "http://" + ip + "/";

        HttpServer server = HttpServer.create(new InetSocketAddress(HTTP_PORT), 4);
        server.createContext("/events", CardputerServerSentEvents::events);
        server.createContext("/", CardputerServerSentEvents::page);
        server.start();
        Serial.println("SSE: open " + url);
        liveAtStart = MCU.getBoardMemory().arenaLiveBytes();
        Serial.print("SSE: live bytes at start ");
        Serial.println(liveAtStart);

        watchKeyboard(display, ip);
    }

    /** Joins the stored network; shows why on the display and returns {@code false} when it cannot. */
    private static boolean join(Display display, Wifi wifi, SecretStore store) {
        String ssid = store.getString("wifi.ssid");
        if (ssid == null) {
            show(display, Display.YELLOW, "No Wi-Fi stored.", "Run CardputerWifiQrProvisioning");
            Serial.println("SSE: no wifi.ssid in the secret store");
            return false;
        }
        String password = store.getString("wifi.password");
        show(display, Display.WHITE, "Joining", ssid);
        wifi.begin(ssid, password == null ? "" : password);
        for (int attempt = 0; attempt < JOIN_ATTEMPTS && wifi.status() != Wifi.STATUS_CONNECTED; attempt++) {
            Delay.millis(500);
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            show(display, Display.RED, "Could not join", ssid);
            Serial.println("SSE: could not join " + ssid);
            return false;
        }
        return true;
    }

    /** Records each key typed and redraws the display when a browser connects, leaves or a key arrives. */
    private static void watchKeyboard(Display display, String ip) {
        Keyboard keyboard = MCU.getKeyboard();
        BoardMemory memory = MCU.getBoardMemory();
        int shownStreams = -1;
        int shownKeys = -1;
        while (true) {
            if (openStreams == 0 && shownStreams > 0) {
                recordLiveBytes(memory);
            }
            keyboard.update();
            if (keyboard.isChanged() && keyboard.isPressed()) {
                for (int index = 0; index < keyboard.keyCount(); index++) {
                    int key = keyboard.keyAt(index);
                    if (key != Keyboard.NONE) {
                        KEYS[keysTyped % KEY_RING] = key;
                        keysTyped = keysTyped + 1;
                    }
                }
            }
            if (openStreams != shownStreams || keysTyped != shownKeys) {
                shownStreams = openStreams;
                shownKeys = keysTyped;
                drawStatus(display, ip, shownStreams, shownKeys);
            }
            Delay.millis(POLL_MS);
        }
    }

    /**
     * Collects once a stream has closed and its worker has let go of the exchange, and reports what survives: the same
     * value after every stream means a stream leaves nothing behind.
     */
    private static void recordLiveBytes(BoardMemory memory) {
        liveAfterLastStream = memory.arenaLiveBytes();
        streamsClosed = streamsClosed + 1;
        Serial.print("SSE: stream ");
        Serial.print(streamsClosed);
        Serial.print(" closed, live bytes ");
        Serial.print(liveAfterLastStream);
        Serial.print(" (at start ");
        Serial.print(liveAtStart);
        Serial.println(")");
    }

    /** {@code GET /}: the page, read from the linked classpath resource. */
    private static void page(HttpExchange exchange) throws IOException {
        try (InputStream resource = CardputerServerSentEvents.class.getResourceAsStream(
                "/http/sse/cardputer-events.html")) {
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(HTTP_OK, resource.available());
            try (OutputStream output = exchange.getResponseBody()) {
                int count;
                while ((count = resource.read(RESOURCE_BUFFER, 0, RESOURCE_BUFFER.length)) >= 0) {
                    if (count > 0) output.write(RESOURCE_BUFFER, 0, count);
                }
            }
        }
    }

    /**
     * {@code GET /events}: streams until the browser goes. The status events double as the heartbeat that notices a
     * closed page within a second, which frees the worker.
     */
    private static void events(HttpExchange exchange) throws IOException {
        if (openStreams > 0) {
            exchange.sendResponseHeaders(HTTP_UNAVAILABLE, -1);
            exchange.getResponseBody().close();
            return;
        }
        openStreams = openStreams + 1;
        Serial.println("SSE: stream opened");
        exchange.getResponseHeaders().set("Content-Type", EventStreamWriter.CONTENT_TYPE);
        exchange.sendResponseHeaders(HTTP_OK, 0);
        Clock clock = MCU.getClock();
        Battery battery = MCU.getBattery();
        BoardMemory memory = MCU.getBoardMemory();
        try (OutputStream body = exchange.getResponseBody()) {
            EVENTS.open(body).retry(2000);
            EVENTS.event("live").data(liveAtStart).data(liveAfterLastStream).send();
            int sentKeys = keysTyped;
            int nextStatus = clock.millis();
            int seconds = 0;
            int steadyFrom = memory.arenaAllocatedBytes();
            while (true) {
                while (sentKeys != keysTyped) {
                    if (keysTyped - sentKeys > KEY_RING) {
                        sentKeys = keysTyped - KEY_RING;
                    }
                    EVENTS.event("key").data(KEYS[sentKeys % KEY_RING]).send();
                    sentKeys = sentKeys + 1;
                }
                if (clock.millis() - nextStatus >= 0) {
                    EVENTS.event("uptime").data(clock.millis() / 1000).send();
                    EVENTS.event("battery").data(battery.levelPercent()).send();
                    int allocated = memory.arenaAllocatedBytes() - steadyFrom;
                    EVENTS.event("memory").data(allocated).send();
                    seconds = seconds + 1;
                    if (seconds % REPORT_PERIOD_S == 0) {
                        Serial.print("SSE: allocated while streaming ");
                        Serial.print(allocated);
                        Serial.print(" bytes in ");
                        Serial.print(seconds);
                        Serial.println(" s");
                    }
                    nextStatus = nextStatus + STATUS_PERIOD_MS;
                }
                Delay.millis(POLL_MS);
            }
        } catch (IOException gone) {
            Serial.println("SSE: stream closed");
        } finally {
            openStreams = openStreams - 1;
        }
    }

    private static void drawStatus(Display display, String ip, int streams, int keys) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(1);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.setCursor(4, 8);
        display.print("Server-Sent Events");
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(4, 28);
        display.print("Open in a browser:");
        display.setTextSize(2);
        display.setCursor(4, 44);
        display.print(ip);
        display.setTextSize(1);
        display.setTextColor(streams > 0 ? Display.GREEN : Display.YELLOW, Display.BLACK);
        display.setCursor(4, 80);
        display.print(streams > 0 ? "Browser connected: type here" : "Waiting for a browser");
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(4, 96);
        display.print("Last key: ");
        int key = keys == 0 ? Keyboard.NONE : KEYS[(keys - 1) % KEY_RING];
        if (key >= ' ' && key < 127) {
            display.print((char) key);
        } else {
            display.print(key == Keyboard.NONE ? "none" : key == Keyboard.ENTER ? "Enter" : "control");
        }
        display.setCursor(4, 112);
        display.print("Live bytes: ");
        printDigits(display, liveAfterLastStream < 0 ? liveAtStart : liveAfterLastStream);
        display.flush();
    }

    /**
     * Prints a non-negative count one character at a time: a redraw while a stream is open must allocate nothing, or
     * the stream's own allocation reading would count it.
     */
    private static void printDigits(Display display, int value) {
        int divisor = 1;
        while (value / divisor >= 10) {
            divisor = divisor * 10;
        }
        for (; divisor > 0; divisor = divisor / 10) {
            display.print((char) ('0' + value / divisor % 10));
        }
    }

    private static void show(Display display, int color, String first, String second) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setTextColor(color, Display.BLACK);
        display.setCursor(4, 40);
        display.println(first);
        display.setCursor(4, 70);
        display.println(second);
        display.flush();
    }
}
