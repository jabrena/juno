package io.github.jabrena.juno.maven;

import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.maven.fixture.TinyProgramClasspath;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.testing.AbstractMojoTestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static io.github.jabrena.juno.maven.MojoConfig.configuration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code juno:flash -Djuno.ota.host}: a real Juno compile and a faked {@code arduino-cli compile}, then the image goes to
 * a fake board, a local HTTP server, instead of a USB port. Never touches a real board.
 */
@DisplayName("juno:flash over Wi-Fi")
class FlashMojoOtaTest extends AbstractMojoTestCase {
    private static final byte[] IMAGE = "fake firmware image".getBytes(StandardCharsets.US_ASCII);

    private final AtomicReference<String> target = new AtomicReference<>();
    private final AtomicReference<byte[]> body = new AtomicReference<>();
    private HttpServer board;
    private int status;
    private String answer;

    @BeforeEach
    @Override
    protected void setUp() throws Exception {
        super.setUp();
        status = 200;
        answer = "Installed: the board restarts into it\n";
        board = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        board.createContext("/ota", exchange -> {
            target.set(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            try (InputStream in = exchange.getRequestBody()) {
                body.set(in.readAllBytes());
            }
            byte[] reply = answer.getBytes(StandardCharsets.US_ASCII);
            exchange.sendResponseHeaders(status, reply.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(reply);
            }
        });
        board.start();
    }

    @AfterEach
    @Override
    protected void tearDown() throws Exception {
        board.stop(0);
        super.tearDown();
    }

    @Test
    @DisplayName("Sends the built image with its size and SHA-256, and skips USB port discovery")
    void shouldSendTheImageToTheBoardInOtaMode() throws Exception {
        // Given
        FlashMojo mojo = otaMojo("flash-ota");
        FakeExecutor executor = new FakeExecutor().respond(0, "Sketch uses 1234 bytes");
        mojo.useExecutor(executor);
        RecordingLog log = new RecordingLog();
        mojo.setLog(log);

        // When
        mojo.execute();

        // Then: only arduino-cli compile ran; the upload went over HTTP, the way scripts/ota-push.sh sends it
        assertThat(executor.invocations()).hasSize(1);
        assertThat(executor.invocations().get(0).arguments()).contains("compile");
        assertThat(target.get()).isEqualTo("POST /ota?size=" + IMAGE.length + "&sha256="
                + NetworkFirmwareUpload.sha256(IMAGE));
        assertThat(body.get()).isEqualTo(IMAGE);
    }

    @Test
    @DisplayName("Explains that the board must be put in OTA mode when it is not waiting")
    void shouldExplainOtaModeWhenTheBoardRefuses() throws Exception {
        // Given
        status = 409;
        answer = "Not in OTA mode: open the board's page, Firmware, Enter OTA mode\n";
        FlashMojo mojo = otaMojo("flash-ota-refused");
        mojo.useExecutor(new FakeExecutor().respond(0, "Sketch uses 1234 bytes"));
        mojo.setLog(new RecordingLog());

        // When & Then
        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoFailureException.class)
                .hasMessageContaining("not waiting for an update: put it in OTA mode first")
                .hasMessageContaining("Enter OTA mode");
    }

    @Test
    @DisplayName("Reports a board that answers with an error")
    void shouldReportAFailedInstall() throws Exception {
        // Given
        status = 500;
        answer = "SHA-256 mismatch\n";
        FlashMojo mojo = otaMojo("flash-ota-failed");
        mojo.useExecutor(new FakeExecutor().respond(0, "Sketch uses 1234 bytes"));
        mojo.setLog(new RecordingLog());

        // When & Then
        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoFailureException.class)
                .hasMessageContaining("refused the image (HTTP 500): SHA-256 mismatch");
    }

    /** A flash Mojo for the tiny program aimed at the fake board, with the image arduino-cli would have left. */
    private FlashMojo otaMojo(String directory) throws Exception {
        String output = "target/juno-mojo-test/" + directory;
        Path build = Path.of(output, "TinyProgramAsm", "build");
        Files.createDirectories(build);
        Files.write(build.resolve("TinyProgramAsm.ino.bin"), IMAGE);
        FlashMojo mojo = lookupEmptyMojo("flash", new File("."));
        return configureMojo(mojo, configuration()
                .set("arduinoCli", "arduino-cli")
                .set("mainClass", "io.github.jabrena.juno.maven.fixture.TinyProgram")
                .set("board", "arduino-uno-r4-wifi")
                .set("outputDirectory", output)
                .set("otaHost", "127.0.0.1:" + board.getAddress().getPort())
                .list("classpathElements", "classpathElement", TinyProgramClasspath.elements())
                .build());
    }

}
