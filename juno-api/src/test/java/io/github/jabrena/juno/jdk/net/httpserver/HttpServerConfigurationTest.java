package io.github.jabrena.juno.jdk.net.httpserver;

import io.github.jabrena.juno.javax.net.ssl.SSLContext;
import io.github.jabrena.juno.jdk.net.InetSocketAddress;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The parts of the board HTTP server subset that run without the board transport. */
class HttpServerConfigurationTest {
    @Test
    void responseContentTypeDefaultsToPlainTextAndKeepsAnyValue() {
        Headers headers = Headers.response();
        assertThat(headers.contentType()).isEqualTo("text/plain");
        headers.set("Content-Type", "application/json");
        assertThat(headers.contentType()).isEqualTo("application/json");
        headers.set("Content-Type", "image/jpeg");
        assertThat(headers.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void responseHeadersOtherThanContentTypeAreIgnored() {
        Headers headers = Headers.response();
        headers.set("Content-Type", "application/json");
        headers.set("Cache-Control", "no-store");
        assertThat(headers.contentType()).isEqualTo("application/json");
    }

    @Test
    void responseHeadersHaveNoRequestValuesAndIgnoreNoSet() {
        Headers response = Headers.response();
        assertThat(response.getFirst("Content-Type")).isNull();
        Headers request = Headers.request();
        request.set("Content-Type", "application/json");
        assertThat(request.contentType()).isEqualTo("text/plain");
    }

    @Test
    void contextsChainInRegistrationOrder() {
        HttpHandler handler = exchange -> {
        };
        HttpContext first = new HttpContext("/", handler, null);
        HttpContext second = new HttpContext("/api", handler, first);
        assertThat(second.path()).isEqualTo("/api");
        assertThat(second.handler()).isSameAs(handler);
        assertThat(second.next()).isSameAs(first);
        assertThat(first.next()).isNull();
        HttpContext third = new HttpContext("/api/led", handler, null);
        first.next(third);
        assertThat(first.next()).isSameAs(third);
    }

    @Test
    void contextsAreStoredMostSpecificFirstForEarlyDispatch() {
        HttpHandler handler = exchange -> {
        };
        HttpContext root = new HttpContext("/", handler, null);
        HttpContext api = new HttpContext("/api", handler, null);
        HttpContext led = new HttpContext("/api/led", handler, null);
        HttpContext ordered = HttpServer.insertOrdered(null, root);
        ordered = HttpServer.insertOrdered(ordered, api);
        ordered = HttpServer.insertOrdered(ordered, led);

        assertThat(ordered).isSameAs(led);
        assertThat(led.next()).isSameAs(api);
        assertThat(api.next()).isSameAs(root);
        assertThat(root.next()).isNull();
    }

    @Test
    void shorterContextsRegisteredLaterAreInsertedAfterMoreSpecificOnes() {
        HttpHandler handler = exchange -> {
        };
        HttpContext led = new HttpContext("/api/led", handler, null);
        HttpContext root = new HttpContext("/", handler, null);
        HttpContext api = new HttpContext("/api", handler, null);
        HttpContext ordered = HttpServer.insertOrdered(null, led);
        ordered = HttpServer.insertOrdered(ordered, root);
        ordered = HttpServer.insertOrdered(ordered, api);

        assertThat(ordered).isSameAs(led);
        assertThat(led.next()).isSameAs(api);
        assertThat(api.next()).isSameAs(root);
        assertThat(root.next()).isNull();
    }

    @Test
    void dispatchPicksTheMostSpecificMatchingPrefix() {
        HttpHandler handler = exchange -> {
        };
        HttpContext root = new HttpContext("/", handler, null);
        HttpContext api = new HttpContext("/api", handler, null);
        HttpContext led = new HttpContext("/api/led", handler, null);
        HttpContext lcd = new HttpContext("/api/lcd", handler, null);
        HttpContext mailbox = new HttpContext("/api/v1/mailbox/", handler, null);
        HttpContext ordered = null;
        for (HttpContext context : new HttpContext[] {root, api, led, lcd, mailbox}) {
            ordered = HttpServer.insertOrdered(ordered, context);
        }

        // Exact matches, including siblings that share all but their last character
        assertThat(HttpServer.matchingContext(ordered, "/api/led")).isSameAs(led);
        assertThat(HttpServer.matchingContext(ordered, "/api/lcd")).isSameAs(lcd);
        assertThat(HttpServer.matchingContext(ordered, "/api")).isSameAs(api);
        assertThat(HttpServer.matchingContext(ordered, "/")).isSameAs(root);
        // Longer paths fall to their longest prefix
        assertThat(HttpServer.matchingContext(ordered, "/api/led/on")).isSameAs(led);
        assertThat(HttpServer.matchingContext(ordered, "/api/v1/mailbox/0f8fad5b-d9cb")).isSameAs(mailbox);
        assertThat(HttpServer.matchingContext(ordered, "/api/lex")).isSameAs(api);
        assertThat(HttpServer.matchingContext(ordered, "/apix")).isSameAs(api);
        assertThat(HttpServer.matchingContext(ordered, "/status")).isSameAs(root);
        // A same-length path that differs only before the last character is not taken for a sibling
        assertThat(HttpServer.matchingContext(ordered, "/xpi/led")).isSameAs(root);
    }

    @Test
    void dispatchFindsNothingWithoutARootContext() {
        HttpHandler handler = exchange -> {
        };
        HttpContext ordered = HttpServer.insertOrdered(null, new HttpContext("/api/led", handler, null));
        ordered = HttpServer.insertOrdered(ordered, new HttpContext("/api", handler, null));

        assertThat(HttpServer.matchingContext(ordered, "/status")).isNull();
        assertThat(HttpServer.matchingContext(ordered, "/ap")).isNull();
        assertThat(HttpServer.matchingContext(ordered, "")).isNull();
        assertThat(HttpServer.matchingContext(null, "/")).isNull();
    }

    @Test
    void anEmptyContextMatchesEveryPath() {
        HttpHandler handler = exchange -> {
        };
        HttpContext empty = new HttpContext("", handler, null);

        assertThat(HttpServer.matchingContext(empty, "/anything")).isSameAs(empty);
        assertThat(HttpServer.matchingContext(empty, "")).isSameAs(empty);
    }

    @Test
    void configuratorKeepsItsSslContext() throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        assertThat(new HttpsConfigurator(context).getSSLContext()).isSameAs(context);
    }

    @Test
    void listenerAddressKeepsItsPort() {
        assertThat(new InetSocketAddress(443).getPort()).isEqualTo(443);
    }

    @Test
    void backlogZeroUsesTheBoardDefaultAndNegativeBacklogIsRejected() {
        assertThat(HttpServer.normalizeBacklog(0)).isEqualTo(HttpServer.DEFAULT_BACKLOG);
        assertThat(HttpServer.normalizeBacklog(8)).isEqualTo(8);
        assertThatThrownBy(() -> HttpServer.normalizeBacklog(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("backlog must not be negative");
    }
}
