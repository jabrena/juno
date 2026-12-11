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
