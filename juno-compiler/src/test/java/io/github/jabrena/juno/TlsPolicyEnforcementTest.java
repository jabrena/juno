package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TLS policy enforcement")
class TlsPolicyEnforcementTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void shouldRejectReachablePlainHttpUnderHttpsOnly() throws Exception {
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.HttpOnlyPolicy", """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
                import io.github.jabrena.juno.annotations.Board;
                import java.net.URI;
                import java.net.http.HttpClient;
                import java.net.http.HttpRequest;
                import java.net.http.HttpResponse;
                @Board(ArduinoNanoEsp32Board.class)
                public final class HttpOnlyPolicy {
                    public static void main(String[] args) throws Exception {
                        HttpClient client = HttpClient.newHttpClient();
                        HttpRequest request = HttpRequest.newBuilder(URI.create("http://example.com/")).build();
                        client.send(request, HttpResponse.BodyHandlers.ofString());
                    }
                }
                """);

        assertThatThrownBy(() -> new JunoCompiler().compile(new CompilationRequest(
                CompilerTestSupport.classpath(temporaryDirectory), "demo.HttpOnlyPolicy", false, Optional.empty(),
                TlsPolicy.HTTPS_ONLY)))
                .isInstanceOf(CompileException.class)
                .hasMessage("TLS policy 'https-only' rejected reachable operations: [PLAIN_HTTP]");
    }
}
