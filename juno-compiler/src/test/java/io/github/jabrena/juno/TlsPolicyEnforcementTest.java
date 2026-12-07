package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TLS policy read from the program's code")
class TlsPolicyEnforcementTest {
    @TempDir
    Path temporaryDirectory;

    @ParameterizedTest(name = "{0} -> {2}")
    @CsvSource(delimiter = '|', textBlock = """
            Default   | HttpClient.newHttpClient()                                                       | DEFAULT    | https
            Audit     | HttpClient.newHttpClient()                                                       | AUDIT      | http
            Always    | HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build()      | AUDIT      | https
            Normal    | HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()      | HTTPS_ONLY | https
            Strict    | HttpClient.newBuilder().sslContext(SSLContext.getInstance("TLS")).build()        | STRICT_TLS | https
            """)
    void shouldReadThePolicyFromTheProgram(String name, String client, TlsPolicy expected, String scheme)
            throws Exception {
        String mainClass = "demo.Policy" + name;
        CompilerTestSupport.compileJava(temporaryDirectory, mainClass, """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
                import io.github.jabrena.juno.annotations.Board;
                import java.net.URI;
                import java.net.http.HttpClient;
                import java.net.http.HttpRequest;
                import java.net.http.HttpResponse;
                import javax.net.ssl.SSLContext;
                @Board(ArduinoNanoEsp32Board.class)
                public final class Policy%s {
                    public static void main(String[] args) throws Exception {
                        HttpClient client = %s;
                        HttpRequest request = HttpRequest.newBuilder(URI.create("%s://example.com/")).build();
                        client.send(request, HttpResponse.BodyHandlers.ofString());
                    }
                }
                """.formatted(name, client, scheme));

        CompilationReport report = new JunoCompiler()
                .compile(CompilerTestSupport.classpath(temporaryDirectory), mainClass).report();

        assertThat(report.tlsPolicy()).isEqualTo(expected);
        assertThat(report.tlsPolicyEvaluation().policy()).isEqualTo(expected);
    }
}
