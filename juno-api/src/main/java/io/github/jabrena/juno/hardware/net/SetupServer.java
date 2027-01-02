package io.github.jabrena.juno.hardware.net;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.hardware.net.http.HttpMethod;
import io.github.jabrena.juno.hardware.net.http.HttpStatus;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;

/**
 * The web server behind {@link WifiProvisioner}'s setup network. Its threads answer the requests and keep one submitted
 * form, which the provisioning thread reads, acts on and clears.
 *
 * @since 0.3.0
 */
final class SetupServer {
    private static final int NOTHING = -1;
    private static final int PAGE_BUFFER = 256;

    private static final String CONNECTING = "<!doctype html><html><body><h1>Connecting...</h1>"
            + "<p>The board is joining the network. If the setup network comes back, the join failed: try again.</p>"
            + "</body></html>";

    private final String networks;
    private final byte[] form = new byte[128];
    /** Set last by the thread that answered the form, so the bytes are complete when another thread sees it. */
    private volatile int formLength = NOTHING;
    private @Nullable HttpServer server;

    /** A server that lists {@code networks}, one SSID per line. */
    SetupServer(String networks) {
        this.networks = networks;
    }

    void start(int port) {
        try {
            HttpServer created = HttpServer.create(new InetSocketAddress(port), 0);
            created.createContext("/", this::answer);
            created.start();
            server = created;
        } catch (IOException exception) {
            throw new IllegalStateException("The setup server did not start");
        }
    }

    /** Closes the port, giving a response still being sent up to a second to finish. */
    void stop() {
        HttpServer running = server;
        if (running != null) {
            running.stop(1);
        }
    }

    boolean formSubmitted() {
        return formLength != NOTHING;
    }

    byte[] form() {
        return form;
    }

    int formLength() {
        return formLength;
    }

    /** Wipes the form, password included, and accepts the next one. */
    void clearForm() {
        for (int i = 0; i < form.length; i++) {
            form[i] = 0;
        }
        formLength = NOTHING;
    }

    /**
     * Answers {@code GET /} with the setup page (the {@code wifi-setup.html} resource, read from flash),
     * {@code GET /networks} with the scanned SSIDs, and {@code POST /connect} by handing the submitted network to
     * {@link WifiProvisioner}.
     */
    private void answer(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().toString();
        if (method.equals(HttpMethod.POST) && path.equals("/connect")) {
            connect(exchange);
        } else if (method.equals(HttpMethod.GET) && path.equals("/")) {
            sendPage(exchange);
        } else if (method.equals(HttpMethod.GET) && path.equals("/networks")) {
            send(exchange, HttpStatus.OK, "text/plain", networks);
        } else {
            send(exchange, HttpStatus.NOT_FOUND, "text/plain", "Not found");
        }
    }

    /**
     * Answers before handing the form over, since joining may drop the phone's connection. A form submitted while the
     * board is still joining an earlier one gets the same page and is ignored.
     */
    private void connect(HttpExchange exchange) throws IOException {
        if (formLength != NOTHING) {
            send(exchange, HttpStatus.OK, "text/html", CONNECTING);
            return;
        }
        int length = 0;
        InputStream body = exchange.getRequestBody();
        int count = body.read(form, 0, form.length);
        while (count > 0) {
            length = length + count;
            count = length < form.length ? body.read(form, length, form.length - length) : 0;
        }
        try {
            send(exchange, HttpStatus.OK, "text/html", CONNECTING);
        } finally {
            // Join even when the phone hung up before the page arrived: it did submit the form.
            formLength = length;
        }
    }

    private void sendPage(HttpExchange exchange) throws IOException {
        try (InputStream page = WifiProvisioner.class.getResourceAsStream(
                "/io/github/jabrena/juno/hardware/net/wifi-setup.html")) {
            if (page == null) {
                send(exchange, HttpStatus.NOT_FOUND, "text/plain", "Not found");
                return;
            }
            byte[] buffer = new byte[PAGE_BUFFER];
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(HttpStatus.OK, page.available());
            try (OutputStream output = exchange.getResponseBody()) {
                int count = page.read(buffer, 0, buffer.length);
                while (count > 0) {
                    output.write(buffer, 0, count);
                    count = page.read(buffer, 0, buffer.length);
                }
            }
        }
    }

    /** Sends {@code text} one byte per character, as the scan decoded the SSIDs. */
    private void send(HttpExchange exchange, int status, String contentType, String text) throws IOException {
        int length = text.length();
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, length == 0 ? -1 : length);
        try (OutputStream output = exchange.getResponseBody()) {
            for (int i = 0; i < length; i++) {
                output.write(text.charAt(i));
            }
        }
    }
}
