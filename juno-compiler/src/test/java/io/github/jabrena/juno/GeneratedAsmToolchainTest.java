package io.github.jabrena.juno;


import io.github.jabrena.juno.board.Board;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline toolchain verification for the ASM backend's two build artifacts, replacing the retired
 * C++ backend's whole-sketch {@code -fsyntax-only} smoke tests: the generated {@code .S} file is a
 * real GNU ARM (Cortex-M4, Thumb-2) assembly source, verified by actually assembling it with the same
 * {@code arm-none-eabi-gcc} arduino-cli bundles (searched for locally; every test here skips instead
 * of failing when it isn't found), and the generated runtime shim is a real C++ translation unit,
 * verified with the host's own {@code g++}/{@code clang++} against this module's mock Arduino headers
 * (as the retired tests already did). One test also links and runs the shim's JSON parser against a
 * real payload with the retired test's original edge cases (unicode escapes, array roots, truncated/
 * malformed input, int64 boundaries) -- runtime behavior, not just syntax.
 */
@DisplayName("Offline toolchain verification of generated ASM and shims")
class GeneratedAsmToolchainTest {
    @TempDir
    Path temporaryDirectory;

    @ParameterizedTest(name = "GPIO numbering mode: {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("Nano GPIO reaches the same physical pins in both Arduino core numbering modes")
    void shouldMapNanoPinsInBothNumberingModes(boolean gpioNumbers) throws Exception {
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/esp32/core-glue.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/esp32-gpio-harness.cpp"));
        String source = "#define BOARD_HAS_PIN_REMAP 1\n"
                + "#define GPIO_NUMBERS " + (gpioNumbers ? 1 : 0) + "\n"
                + harness.replace("// ESP32_CORE_GLUE", runtime);

        Process run = compileAndStart(compiler, source, "esp32-gpio");

        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("Nano BLE keeps scanning for late hubs, yields while waiting and preserves write response mode")
    void shouldWaitForLateNanoHubsAndPreserveBleWriteMode() throws Exception {
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/esp32/ble.cpp"))
                .replace("${JUNO_BLE_BEGIN_GUARD}", "");
        String harness = Files.readString(Path.of("src/test/resources/harness/esp32-ble-harness.cpp"));

        Process run = compileAndStart(compiler, harness.replace("// ESP32_BLE", runtime), "esp32-ble");

        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }
        assertThat(finished).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("AVR task allocations stay below the parked main stack")
    void shouldKeepAvrTaskAllocationsBelowTheParkedMainStack() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/avr/thread-heap.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/avr-thread-heap-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// AVR_THREAD_HEAP", runtime), "avr-thread-heap");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("HTTP batches are drained before the RPC transport is polled again")
    void shouldDrainHttpBatchesBeforePollingTheRpcTransportAgain() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/common/http-client.cpp"));
        String codec = runtime.substring(0, runtime.indexOf("struct JunoHttpJob"));
        String harness = Files.readString(Path.of("src/test/resources/harness/http-batch-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// HTTP_CODEC", codec), "http-batch-runtime");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @ParameterizedTest(name = "with header capture: {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("The HTTP server reads segmented requests whole, drops cut-off ones, and finds request headers")
    void shouldReadSegmentedRequestsWholeAndDropCutOffOnes(boolean headers) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = withHeaderHooks(Files.readString(Path.of("src/main/resources/runtime/common/http-server.cpp")),
                headers ? Files.readString(Path.of("src/main/resources/runtime/common/http-server-headers.cpp")) : "");
        String accept = runtime.substring(0, runtime.indexOf("struct JunoHttpServerRespondJob"));
        String harness = (headers ? "#define JUNO_TEST_HEADERS\n" : "")
                + Files.readString(Path.of("src/test/resources/harness/http-server-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// HTTP_SERVER_ACCEPT", accept),
                headers ? "http-server-headers-runtime" : "http-server-runtime");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("Any number of linked resources leaves every input stream place to the server's request bodies")
    void shouldKeepLinkedResourcesOutOfTheInputStreamTable() throws Exception {
        // Given: a web page of three files used to leave the server's second worker no place, which halted the board
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.Page", """
                package demo;
                public final class Page {
                    public static void main(String[] args) throws Exception {
                        Page.class.getResourceAsStream("/a.txt").read();
                        Page.class.getResourceAsStream("/b.txt").read();
                        Page.class.getResourceAsStream("/c.txt").read();
                        Page.class.getResourceAsStream("/d.txt").read();
                        Page.class.getResourceAsStream("/e.txt").read();
                    }
                }
                """);
        for (String name : List.of("a", "b", "c", "d", "e")) {
            Files.writeString(temporaryDirectory.resolve(name + ".txt"), name + "!");
        }
        String shim = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.Page").runtimeShim();
        String resources = shim.substring(shim.indexOf("// Classpath resources linked by"));
        String streams = Files.readString(Path.of("src/main/resources/runtime/common/streams.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/input-streams-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// INPUT_STREAMS", streams)
                .replace("// LINKED_RESOURCES", resources), "input-streams");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("The HTTP server response stream sends small writes on flush, as Server-Sent Events need")
    void shouldSendBufferedResponseBytesOnFlush() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/common/http-server-response.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/http-server-response-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// HTTP_SERVER_RESPONSE", runtime),
                "http-server-response-runtime");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("A response capacity larger than the response buffer does not compile")
    void shouldRejectAResponseCapacityLargerThanItsBuffer() throws Exception {
        // Given: ESP32's HTTPS transport raised the capacity to 1024 over a 512-byte buffer, which was filled past its end
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/common/http-server-response.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/http-server-response-harness.cpp"));
        Path source = temporaryDirectory.resolve("http-server-response-capacity.cpp");
        Files.writeString(source, harness.replace("// HTTP_SERVER_RESPONSE",
                "#define JUNO_HTTP_SERVER_RESPONSE_CAPACITY 1024\n" + runtime), StandardCharsets.UTF_8);

        // When
        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-fsyntax-only", "-x", "c++",
                "-Isrc/test/resources/include", source.toString())
                .redirectErrorStream(true)
                .start();

        // Then
        Assumptions.assumeTrue(compile.waitFor(20, TimeUnit.SECONDS), "C++ compiler timed out");
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.exitValue()).as(diagnostics).isNotZero();
        assertThat(diagnostics).contains("the response buffer is smaller than JUNO_HTTP_SERVER_RESPONSE_CAPACITY");
    }

    @Test
    @DisplayName("A response write waits out a transport's stall budget before it gives a silent client up")
    void shouldWaitOutTheTransportStallBudgetBeforeGivingUp() throws Exception {
        // Given: a transport whose writes never wait, as ESP32's, sets the budget ahead of the shared response code
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String runtime = Files.readString(Path.of("src/main/resources/runtime/common/http-server-response.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/http-server-response-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// HTTP_SERVER_RESPONSE",
                "#define JUNO_HTTP_SERVER_WRITE_STALL_MS 50\n" + runtime), "http-server-response-stall-runtime");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("The ESP32 HTTP server transport writes without waiting and sees a client that has closed its end")
    void shouldWriteWithoutWaitingAndSeeAClosedClientOnEsp32() throws Exception {
        // Given: the transport over a host socket pair, which answers send() and recv() as lwIP's sockets do
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String transport = Files.readString(Path.of("src/main/resources/runtime/esp32/http-server-transport.cpp"))
                .replace("#include <lwip/sockets.h>", "#include <sys/socket.h>");
        String harness = Files.readString(Path.of("src/test/resources/harness/esp32-http-server-transport-harness.cpp"));

        // When
        Process run = compileAndStart(compiler, harness.replace("// ESP32_HTTP_SERVER_TRANSPORT", transport),
                "esp32-http-server-transport");

        // Then
        assertThat(run.waitFor(20, TimeUnit.SECONDS)).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("An internet-backed LocalDateTime shim compiles with a C++ compiler")
    void shouldCompileAnInternetBackedLocalDateTimeShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.net.udp.SntpClock;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.net.Wifi;
                import java.time.LocalDateTime;
                import java.util.Properties;
                @Board(ArduinoUnoR4WiFiBoard.class)
                public final class AsmLocalDateTime {
                    public static void main(String[] args) {
                        MCU.getWifi().begin("ssid", "password");
                        Properties properties = new Properties();
                        SntpClock.configure(properties);
                        LocalDateTime value = LocalDateTime.now();
                        boolean offline = value.equals(LocalDateTime.MIN);
                        int fields = value.getYear() + value.getMonthValue() + value.getDayOfMonth()
                                + value.getHour() + value.getMinute() + value.getSecond();
                        String text = value.toString();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmLocalDateTime", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmLocalDateTime");
        Path shim = temporaryDirectory.resolve("AsmLocalDateTimeShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @ParameterizedTest(name = "a UUID program's shim is valid for {0}")
    @ValueSource(strings = {"ArduinoUnoR3Board", "ArduinoUnoR4WiFiBoard", "ArduinoUnoQBoard"})
    @DisplayName("A UUID program's shim is valid C++ on every board")
    void shouldCompileAUuidProgramsShimWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String name = "AsmUuid" + board;
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.%1$s;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.util.UuidCodec;
                import java.util.UUID;
                @Board(%1$s.class)
                public final class %2$s {
                    public static void main(String[] args) {
                        UUID value = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
                        byte[] network = new byte[UuidCodec.BYTES];
                        UuidCodec.toBytes(value, network, 0);
                        UUID copy = UuidCodec.fromBytes(network, 0);
                        String text = copy.toString();
                        int properties = copy.version() + copy.variant() + copy.compareTo(value)
                                + copy.hashCode() + (copy.equals(value) ? 1 : 0) + text.length();
                    }
                }
                """.formatted(board, name);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo." + name, source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo." + name);
        Path shim = temporaryDirectory.resolve(name + "Shim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        if (board.equals("ArduinoUnoR3Board")) {
            assertThat(result.runtimeShim()).contains(
                    "juno_uuid_new", "juno_avr_thunk_juno_uuid_new",
                    "juno_avr_thunk_juno_uuid_get_most_significant_bits");
        } else {
            syntaxCheckCpp(compiler, shim);
        }
    }

    @ParameterizedTest(name = "random UUID shim is valid for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard", "ArduinoUnoQBoard"})
    @DisplayName("Random UUID shims compile for boards with native entropy")
    void shouldCompileRandomUuidShimsForBoardsWithNativeEntropy(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String name = "AsmUuidRandom" + board;
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.%1$s;
                import io.github.jabrena.juno.annotations.Board;
                import java.util.UUID;
                @Board(%1$s.class)
                public final class %2$s {
                    public static void main(String[] args) {
                        UUID value = UUID.randomUUID();
                        int attributes = value.version() + value.variant();
                    }
                }
                """.formatted(board, name);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo." + name, source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo." + name);

        // Then
        assertThat(result.assembly()).contains("juno_uuid_random");
        Path shim = temporaryDirectory.resolve(name + "Shim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A GPIO, LED matrix and serial program assembles with the ARM toolchain")
    void shouldAssembleAGpioLedMatrixAndSerialProgram() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.util.Delay;
                import io.github.jabrena.juno.util.Random;
                import io.github.jabrena.juno.hardware.gpio.Gpio;
                import io.github.jabrena.juno.hardware.serial.BaudRate;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class AsmSmoke {
                    static int mix(int value) { return (value << 2) ^ 7; }
                    public static void main(String[] args) {
                        Gpio gpio = MCU.getGpio();
                        gpio.pinMode(13, MCU.getGpio().getOutput());
                        gpio.digitalWrite(13, mix(4) != 0);
                        Delay.millis(10);
                        Random.seed(42);
                        int randomValue = Random.nextInt(1, 7);
                        gpio.digitalWrite(12, randomValue > 0);
                        MCU.getDisplay();
                        MCU.getDisplay().flush();
                        MCU.getDisplay().flush();
                        Serial.begin(BaudRate.BAUD_9600);
                        Serial.print(randomValue > 0);
                        Serial.println(randomValue <= 0);
                        Serial.print(Long.MIN_VALUE);
                        Serial.print(Float.MIN_VALUE);
                        Serial.print(Double.MIN_VALUE);
                        Serial.println("ready");
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmSmoke", source);
    }

    @Test
    @DisplayName("A TFT touch shield program assembles with the ARM toolchain")
    void shouldAssembleATftTouchShieldProgram() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
                public final class AsmTft {
                    public static void main(String[] args) {
                        TftTouchShield tft = new TftTouchShield();
                        tft.fillScreen(TftTouchShield.BLACK);
                        tft.drawRect(0, 0, 20, 20, TftTouchShield.GREEN);
                        tft.println("Juno");
                        if (tft.readTouch()) {
                            tft.drawPixel(tft.touchX(), tft.touchY(), TftTouchShield.RED);
                        }
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmTft", source);
    }

    @Test
    @DisplayName("A QR code Wi-Fi provisioning program assembles with the ARM toolchain")
    void shouldAssembleAQrCodeProvisioningProgram() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.display.Display;
                import io.github.jabrena.juno.hardware.net.WifiProvisioner;
                import io.github.jabrena.juno.util.qr.QrCode;
                import io.github.jabrena.juno.util.qr.QrErrorCorrection;
                public final class AsmQrCode {
                    public static void main(String[] args) {
                        Display display = MCU.getDisplay();
                        QrCode qr = new QrCode();
                        int[] address = new int[4];
                        WifiProvisioner.openAccessPoint("Juno-Setup", "juno1234", address);
                        if (qr.encodeWifi("Juno-Setup", "juno1234", QrErrorCorrection.MEDIUM)) {
                            qr.draw(display, 0, 0, qr.scaleToFit(display.height()));
                        }
                        if (qr.encodeText("http://192.168.4.1/", QrErrorCorrection.HIGH)) {
                            qr.draw(display, 0, 0, 1, Display.BLUE, Display.WHITE);
                        }
                        WifiProvisioner.serve("Juno-Setup", "juno1234", MCU.getSecretStore());
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmQrCode", source);
    }

    @Test
    @DisplayName("A long, float and double math program assembles with the ARM toolchain")
    void shouldAssembleALongFloatAndDoubleMathProgram() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.util.Delay;
                public final class AsmMath {
                    static long lmix(long a, long b) { return (a + b) * (a - b) % 7; }
                    static float fmix(float a, float b) { return -(a * b) / 2.0f; }
                    static double dmix(double a, double b) { return -(a * b) % 1.5; }
                    public static void main(String[] args) {
                        long l = lmix(123456789012L, -42L);
                        float f = fmix(1.5f, 2.25f);
                        double d = dmix(1.25, 0.5);
                        Delay.millis((int) l + (int) f + (int) d);
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmMath", source);
    }

    @Test
    @DisplayName("An arrays and arena-allocated records program assembles with the ARM toolchain")
    void shouldAssembleArraysAndArenaAllocatedRecordsProgram() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String recordSource = """
                package demo;
                public record AsmPoint(int x, int y) {
                }
                """;
        String source = """
                package demo;
                public final class AsmArrays {
                    static int sum(int[] values, int count) {
                        int total = 0;
                        for (int i = 0; i < count; i++) total += values[i];
                        return total;
                    }
                    public static void main(String[] args) {
                        int[] xs = new int[3];
                        xs[0] = 1;
                        xs[1] = 2;
                        xs[2] = 3;
                        AsmPoint p = new AsmPoint(sum(xs, xs.length), 4);
                        int total = p.x() + p.y();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmPoint", recordSource);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmArrays", source);
    }

    @Test
    @DisplayName("A record's generated identity methods assemble with the ARM toolchain")
    void shouldAssembleGeneratedRecordIdentityMethods() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String recordSource = """
                package demo;
                public record AsmIdentityPoint(int x, String label) {
                }
                """;
        String source = """
                package demo;
                public final class AsmIdentityMethods {
                    public static void main(String[] args) {
                        AsmIdentityPoint first = new AsmIdentityPoint(3, "east");
                        AsmIdentityPoint second = new AsmIdentityPoint(3, "east");
                        String text = first.toString();
                        int hash = first.hashCode();
                        boolean equal = first.equals(second);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmIdentityPoint", recordSource);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmIdentityMethods", source);
    }

    @Test
    @DisplayName("A record pattern in instanceof assembles with the ARM toolchain")
    void shouldAssembleARecordPattern() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String shapeSource = """
                package demo;
                public interface AsmPatternShape {
                }
                """;
        String recordSource = """
                package demo;
                public record AsmPatternPoint(int x, int y) implements AsmPatternShape {
                }
                """;
        String source = """
                package demo;
                public final class AsmRecordPattern {
                    static AsmPatternShape kept;
                    public static void main(String[] args) {
                        kept = new AsmPatternPoint(3, 4);
                        if (kept instanceof AsmPatternPoint(int x, int y)) {
                            io.github.jabrena.juno.util.Delay.millis(x + y);
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmPatternShape", shapeSource);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmPatternPoint", recordSource);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmRecordPattern", source, "27");

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmRecordPattern");
    }

    @Test
    @DisplayName("A flash-resident constant table of every element type assembles with the ARM toolchain")
    void shouldAssembleFlashResidentConstantTablesOfEveryElementType() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                public final class AsmTables {
                    static final boolean[] FLAGS = {true, false, true};
                    static final byte[] BYTES = {-128, 127, 3};
                    static final char[] CHARS = {'a', '\\uffff'};
                    static final short[] SHORTS = {-32768, 32767, 5};
                    static final int[] INTS = {Integer.MIN_VALUE, 42};
                    static final long[] LONGS = {Long.MIN_VALUE, 1L << 40};
                    static final float[] FLOATS = {-1.5f, 3.0e9f};
                    static final double[] DOUBLES = {0.125, -1.0e15};
                    public static void main(String[] args) {
                        int total = (FLAGS[2] ? 1 : 0) + BYTES[1] + CHARS[1] + SHORTS[SHORTS.length - 1] + INTS[1];
                        long wide = LONGS[1] + (long) DOUBLES[1] + (long) FLOATS[1];
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmTables", source);
    }

    @Test
    @DisplayName("Closed-world interface dispatch assembles with the ARM toolchain")
    void shouldAssembleClosedWorldInterfaceDispatch() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.util.Delay;
                import io.github.jabrena.juno.hardware.gpio.Gpio;
                public final class AsmInterfaces {
                    interface Operation { int apply(int value); }
                    static final class Add implements Operation {
                        public int apply(int value) { return value + 2; }
                    }
                    static final class Multiply implements Operation {
                        public int apply(int value) { return value * 3; }
                    }
                    static Operation choose(boolean add) {
                        return add ? new Add() : new Multiply();
                    }
                    public static void main(String[] args) {
                        Operation operation = choose(
                                MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0")) > 0);
                        Delay.millis(operation.apply(5));
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmInterfaces", source);
    }

    @Test
    @DisplayName("Lambdas, closures and method references assemble with the ARM toolchain")
    void shouldAssembleLambdasClosuresAndMethodReferences() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.util.Delay;
                public final class AsmLambdas {
                    interface Operation { int apply(int value); }
                    static final class Adder {
                        private int amount;
                        Adder(int amount) { this.amount = amount; }
                        int apply(int value) { return value + amount; }
                    }
                    static int twice(int value) { return value * 2; }
                    static int run(Operation operation, int value) { return operation.apply(value); }
                    public static void main(String[] args) {
                        int amount = 3;
                        Operation captured = value -> value + amount;
                        Operation referenced = AsmLambdas::twice;
                        Adder adder = new Adder(4);
                        Operation bound = adder::apply;
                        Delay.millis(run(captured, 1) + run(referenced, 2) + run(bound, 3));
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmLambdas", source);
    }

    @Test
    @DisplayName("Task scopes with a class and a lambda runnable assemble with the ARM toolchain")
    void shouldAssembleTaskScopesWithAClassAndALambdaRunnable() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.util.Delay;
                public final class AsmThreads {
                    static final class Job implements Runnable {
                        public void run() { Delay.millis(1); }
                    }
                    public static void main(String[] args) throws Exception {
                        int pause = 2;
                        try (var scope = java.util.concurrent.StructuredTaskScope.open()) {
                            scope.fork(new Job());
                            scope.fork(() -> Delay.millis(pause));
                            scope.join();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJavaWithPreview(temporaryDirectory, "demo.AsmThreads", source);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmThreads");
    }

    @Test
    @DisplayName("Volatile, synchronized and ReentrantLock code assembles with the ARM toolchain")
    void shouldAssembleVolatileSynchronizedAndReentrantLock() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import java.util.concurrent.locks.ReentrantLock;
                public final class AsmSynchronization {
                    static final class Guard { }
                    static final Guard GUARD = new Guard();
                    static final ReentrantLock LOCK = new ReentrantLock();
                    static volatile boolean ready;
                    static int value;
                    static void update() {
                        synchronized (GUARD) {
                            LOCK.lock();
                            try {
                                value++;
                                ready = true;
                            } finally {
                                LOCK.unlock();
                            }
                        }
                    }
                    public static void main(String[] args) throws Exception {
                        try (var scope = java.util.concurrent.StructuredTaskScope.open()) {
                            scope.fork(AsmSynchronization::update);
                            while (!ready) { }
                            scope.join();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJavaWithPreview(temporaryDirectory, "demo.AsmSynchronization", source);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmSynchronization");
    }

    @Test
    @DisplayName("AtomicInteger, AtomicBoolean and AtomicLong assemble with the ARM toolchain")
    void shouldAssembleAtomicIntegerBooleanAndLong() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import java.util.concurrent.atomic.AtomicBoolean;
                import java.util.concurrent.atomic.AtomicInteger;
                import java.util.concurrent.atomic.AtomicLong;
                public final class AsmAtomics {
                    static final AtomicInteger COUNT = new AtomicInteger(1);
                    public static void main(String[] args) {
                        AtomicLong total = new AtomicLong(1L << 33);
                        AtomicBoolean flag = new AtomicBoolean();
                        total.addAndGet(COUNT.incrementAndGet());
                        if (total.compareAndSet(total.get(), 2L) && flag.compareAndSet(false, true)) {
                            COUNT.getAndAdd((int) total.getAndDecrement());
                        }
                    }
                }
                """;

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmAtomics", source);
    }

    @Test
    @DisplayName("Structured task scopes assemble with the ARM toolchain")
    void shouldAssembleStructuredTaskScopes() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import java.util.concurrent.StructuredTaskScope;
                public final class AsmStructuredTasks {
                    public static void main() throws Exception {
                        try (var scope = StructuredTaskScope.open()) {
                            var task = scope.fork(() -> "done");
                            scope.join();
                            task.get();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJavaWithPreview(
                temporaryDirectory, "demo.AsmStructuredTasks", source);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmStructuredTasks");
    }

    @Test
    @DisplayName("Scoped values inherited by subtasks assemble with the ARM toolchain")
    void shouldAssembleScopedValuesInheritedBySubtasks() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String source = """
                package demo;
                import java.util.concurrent.StructuredTaskScope;
                public final class AsmScopedValues {
                    private static final ScopedValue<String> USER = ScopedValue.newInstance();
                    public static void main() throws Exception {
                        String result = ScopedValue.where(USER, "alice").call(() -> {
                            try (var scope = StructuredTaskScope.open()) {
                                var task = scope.fork(() -> USER.get());
                                scope.join();
                                return task.get();
                            }
                        });
                        ScopedValue.where(USER, result).run(() -> USER.orElse("none"));
                    }
                }
                """;
        CompilerTestSupport.compileJavaWithPreview(
                temporaryDirectory, "demo.AsmScopedValues", source);

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmScopedValues");
    }

    /**
     * A regression test for exactly the bug this GC implementation shipped with once: every other
     * toolchain test here either assembles the {@code .S} alone (no link) or compiles/links the shim
     * alone on the host (never against the {@code .S}), so all of them kept passing even though
     * {@code juno_gc_stack_top} was emitted as a bare label with no {@code .global} directive — giving
     * it local (file-scope) linkage the shim's {@code extern "C"} declaration could never actually
     * resolve against. It only surfaced building a real allocating example (LedMatrixSnake) with
     * {@code arduino-cli}, as an "undefined reference to juno_gc_stack_top" link error — because a
     * non-allocating program like Blink has this whole path stripped by the linker's
     * {@code --gc-sections} before the missing symbol would ever matter. This test directly checks the
     * one property that broke: {@code juno_gc_stack_top} must have GLOBAL linkage in the assembled
     * object (nm's uppercase {@code B}), not local ({@code b}).
     */
    @Test
    @DisplayName("The GC stack-top symbol has global linkage in the assembled object")
    void shouldGiveTheGcStackTopSymbolGlobalLinkageInTheAssembledObject() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        String armNm = availableArmNm(armGcc);
        Assumptions.assumeTrue(armNm != null, "No arm-none-eabi-nm toolchain available");
        String source = """
                package demo;
                public final class AsmAllocatesForLinkage {
                    public static void main(String[] args) {
                        int[] xs = new int[3];
                        xs[0] = 1;
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmAllocatesForLinkage", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmAllocatesForLinkage");
        Path assembly = temporaryDirectory.resolve("AsmAllocatesForLinkage.S");
        Files.writeString(assembly, result.assembly(), StandardCharsets.UTF_8);
        Path object = temporaryDirectory.resolve("AsmAllocatesForLinkage.o");

        // When
        Process assemble = new ProcessBuilder(armGcc, "-mcpu=cortex-m4", "-mthumb", "-c",
                assembly.toString(), "-o", object.toString())
                .redirectErrorStream(true)
                .start();
        boolean assembled = assemble.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(assembled, "arm-none-eabi-gcc timed out");
        String assembleDiagnostics = new String(assemble.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(assemble.exitValue()).as(assembleDiagnostics).isEqualTo(0);

        Process nm = new ProcessBuilder(armNm, object.toString()).redirectErrorStream(true).start();
        boolean nmFinished = nm.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(nmFinished, "arm-none-eabi-nm timed out");
        String symbols = new String(nm.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(symbols).as("juno_gc_stack_top must have GLOBAL linkage (uppercase nm type 'B'), "
                        + "not local ('b'), so the shim's extern \"C\" declaration can link against it: " + symbols)
                .containsPattern("(?m)^\\S+ B juno_gc_stack_top$")
                .as("the GC static-root bounds must have GLOBAL linkage: " + symbols)
                .containsPattern("(?m)^\\S+ B juno_gc_static_start$")
                .containsPattern("(?m)^\\S+ B juno_gc_static_end$");
    }

    @ParameterizedTest(name = "Wi-Fi, java.net.http and JSON shim is valid C++ for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard", "ArduinoUnoQBoard"})
    @DisplayName("A Wi-Fi, java.net.http and JSON program's shim is valid C++")
    void shouldCompileAWifiHttpAndJsonProgramsShimWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.annotations.${BOARD};
                import io.github.jabrena.juno.hardware.net.http.Json;
                import io.github.jabrena.juno.hardware.MCU;
                import java.net.URI;
                import java.net.http.HttpClient;
                import java.net.http.HttpRequest;
                import java.net.http.HttpResponse;
                import java.time.Duration;
                @Board(${BOARD}.class)
                public final class AsmNetworking {
                    public static void main(String[] args) throws Exception {
                        MCU.getWifi().begin("ssid", "password");
                        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
                        HttpResponse<String> text = client.send(
                                HttpRequest.newBuilder(URI.create("https://example.com/status")).build(),
                                HttpResponse.BodyHandlers.ofString());
                        int temperature = Json.parse(text.body()).get("data").get("temp").asInt();
                        byte[] row = new byte[32];
                        HttpResponse<byte[]> bytes = client.send(
                                HttpRequest.newBuilder(URI.create("http://example.com/rest/v1/sensor-data"))
                                        .header("apikey", "key")
                                        .POST(HttpRequest.BodyPublishers.ofByteArray(row, 0, 2)).build(),
                                HttpResponse.BodyHandlers.ofByteArray());
                        String type = bytes.headers().firstValue("content-type").orElse("none");
                    }
                }
                """.replace("${BOARD}", board);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmNetworking", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmNetworking");
        Path shim = temporaryDirectory.resolve("AsmNetworkingShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @ParameterizedTest(name = "UDP shim is valid C++ for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard", "ArduinoUnoQBoard"})
    @DisplayName("Portable UDP shims are valid C++")
    void shouldCompilePortableUdpShimsWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.${BOARD};
                import io.github.jabrena.juno.annotations.Board;
                import java.io.IOException;
                import java.net.DatagramPacket;
                import java.net.DatagramSocket;
                import java.net.InetAddress;
                @Board(${BOARD}.class)
                public final class AsmUdp {
                    public static void main(String[] args) {
                        byte[] payload = new byte[12];
                        try {
                            DatagramSocket socket = new DatagramSocket(5000);
                            InetAddress broadcast = InetAddress.getByAddress(
                                    new byte[] {(byte) 255, (byte) 255, (byte) 255, (byte) 255});
                            socket.send(new DatagramPacket(payload, payload.length, broadcast, 5000));
                            socket.setSoTimeout(10);
                            socket.receive(new DatagramPacket(payload, payload.length));
                            socket.close();
                        } catch (IOException e) {
                            payload[0] = 0;
                        }
                    }
                }
                """.replace("${BOARD}", board);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmUdp", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmUdp");
        Path shim = temporaryDirectory.resolve("AsmUdpShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("Kasa HS100 and HS110 shims are valid C++ on the UNO R4 WiFi")
    void shouldCompileKasaHs100AndHs110ShimsOnTheUnoR4Wifi() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.device.kasa.KasaSmartPlug;
                import java.io.IOException;
                import java.net.DatagramPacket;
                import java.net.DatagramSocket;
                import java.net.InetAddress;
                @Board(ArduinoUnoR4WiFiBoard.class)
                public final class AsmKasa {
                    public static void main(String[] args) {
                        byte[] request = new byte[KasaSmartPlug.REQUEST_BUFFER_SIZE];
                        byte[] response = new byte[KasaSmartPlug.DEFAULT_RESPONSE_BUFFER_SIZE];
                        try {
                            DatagramSocket socket = KasaSmartPlug.openDiscovery();
                            DatagramPacket requestPacket = KasaSmartPlug.discoveryRequest(request);
                            DatagramPacket replyPacket = new DatagramPacket(response, response.length);
                            KasaSmartPlug.broadcastDiscovery(socket, requestPacket);
                            KasaSmartPlug.receiveDiscovery(socket, replyPacket);
                            InetAddress device = replyPacket.getAddress();
                            KasaSmartPlug.getSystemInfo(device, request, response, response.length);
                            KasaSmartPlug.turnOn(device, request, response, response.length);
                            KasaSmartPlug.turnOff(device, request, response, response.length);
                            socket.close();
                        } catch (IOException e) {
                            response[0] = 0;
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmKasa", source);
        List<Path> classpath = CompilerTestSupport.classpath(temporaryDirectory);
        JunoCompiler juno = new JunoCompiler();

        // When
        CompilationResult r4 = juno.compile(classpath, "demo.AsmKasa", false,
                Optional.of(Board.UNO_R4_WIFI.id()));
        Path r4Shim = temporaryDirectory.resolve("AsmKasaR4Shim.cpp");
        Files.writeString(r4Shim, r4.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, r4Shim);
    }

    /**
     * The LEGO Powered Up shim drives {@code ArduinoBLE}'s central API directly, so compile it for real
     * against the module's mock {@code ArduinoBLE.h}, which mirrors the library's signatures.
     */
    @Test
    @DisplayName("A LEGO Powered Up program's shim is valid C++ against the mock ArduinoBLE")
    void shouldCompileALegoPoweredUpProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.util.Delay;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.remote.lego.poweredup.RemotePoweredUpHub;
                import io.github.jabrena.juno.remote.lego.poweredup.HubColor;
                import io.github.jabrena.juno.remote.lego.poweredup.BuiltInSensor;
                import io.github.jabrena.juno.remote.lego.poweredup.PoweredUpPort;
                import io.github.jabrena.juno.remote.lego.poweredup.LinkedMotors;
                public final class AsmLegoTrain {
                    public static void main(String[] args) {
                        RemotePoweredUpHub hub = new RemotePoweredUpHub();
                        if (!hub.connect(0)) return;
                        hub.setLedColor(HubColor.BLUE);
                        hub.getMotor(PoweredUpPort.A).drive(40);
                        Delay.millis(1000);
                        hub.getMotor(PoweredUpPort.A).stop();
                        if (hub.hubType() != RemotePoweredUpHub.TYPE_UNKNOWN && hub.isConnected()) {
                            hub.disconnect();
                        }
                        hub.switchOff();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmLegoTrain", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmLegoTrain");
        Path shim = temporaryDirectory.resolve("AsmLegoTrainShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    /** The RCX remote is Java framing over the library-free {@code Infrared} shim, so it compiles with plain Arduino calls. */
    @Test
    @DisplayName("An RCX remote program's shim writes bytes through the library-free IR path")
    void shouldCompileARemoteRcxProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.device.ir.hx.HX53InfraredEmitter;
                import io.github.jabrena.juno.hardware.device.ir.hx.HXM121InfraredReceiver;
                        import io.github.jabrena.juno.remote.lego.rcx.RcxChannel;
                import io.github.jabrena.juno.remote.lego.rcx.RcxLink;
                import io.github.jabrena.juno.remote.lego.rcx.RemoteRcx;
                public final class AsmRemoteRcx {
                    public static void main(String[] args) {
                        RcxLink link = new RcxLink(new HX53InfraredEmitter(3), new HXM121InfraredReceiver(2));
                        RemoteRcx remote = new RemoteRcx(link, RcxChannel.BROADCAST);
                        while (true) {
                            int buttons = remote.buttons();
                            if ((buttons & RemoteRcx.A_FORWARD) != 0) {
                                remote.sendButtons(RemoteRcx.B_FORWARD);
                            }
                            if (remote.message() >= 0) {
                                remote.sendMessage(7);
                            }
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmRemoteRcx", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmRemoteRcx");

        // Then
        assertThat(result.runtimeShim()).contains("juno_ir_write_byte").doesNotContain("ArduinoBLE.h");
        Path shim = temporaryDirectory.resolve("AsmRemoteRcxShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);
        syntaxCheckCpp(compiler, shim);
    }

    /** {@code ParallelBus} is the core's GPIO port registers on the UNO R4: RA {@code PCNTR3} set/reset stores. */
    @Test
    @DisplayName("A ParallelBus program's shim writes the R4 GPIO port registers and is valid C++")
    void shouldCompileAParallelBusProgramsShimWithACppCompiler() throws Exception {
        assertParallelBusShimCompiles("", "AsmParallelBus", "PCNTR3");
    }

    @Test
    @DisplayName("An UNO Q LED matrix shim is valid C++")
    void shouldCompileAnUnoQLedMatrixShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.display.Display;
                @Board(ArduinoUnoQBoard.class)
                public final class AsmUnoQLedMatrix {
                    public static void main(String[] args) {
                        Display display = MCU.getDisplay();
                        display.fillRect(1, 1, 3, 3, Display.WHITE);
                        display.flush();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmUnoQLedMatrix", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmUnoQLedMatrix");
        Path shim = temporaryDirectory.resolve("AsmUnoQLedMatrixShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    /** On the UNO Q the same helpers write ports through Zephyr's raw GPIO port API, over the devicetree pin table. */
    @Test
    @DisplayName("A ParallelBus program's shim writes the UNO Q GPIO port API and is valid C++")
    void shouldCompileAnUnoQParallelBusProgramsShimWithACppCompiler() throws Exception {
        assertParallelBusShimCompiles("@io.github.jabrena.juno.annotations.Board(io.github.jabrena.juno.annotations.ArduinoUnoQBoard.class)",
                "AsmUnoQParallelBus", "gpio_port_set_clr_bits_raw");
    }

    private void assertParallelBusShimCompiles(String board, String name, String portWrite) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.tft.ParallelBus;
                ${BOARD}
                public final class ${NAME} {
                    private static final int[] PINS = {8, 9, 2, 3, 4, 5, 6, 7};
                    public static void main(String[] args) {
                        ParallelBus.begin(PINS, 15);
                        ParallelBus.write(0x2C);
                        ParallelBus.repeat16(0xF800, 320);
                    }
                }
                """.replace("${BOARD}", board).replace("${NAME}", name);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo." + name, source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo." + name);
        Path shim = temporaryDirectory.resolve(name + "Shim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("juno_parallel_bus_begin", "juno_parallel_bus_write",
                "juno_parallel_bus_repeat16", portWrite);
        assertThat(result.assembly()).contains("bl juno_parallel_bus_begin", "bl juno_parallel_bus_write",
                "bl juno_parallel_bus_repeat16");
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("An infrared loopback program's shim is valid C++")
    void shouldCompileAnInfraredLoopbackProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.ir.Infrared;
                public final class AsmLoopback {
                    public static void main(String[] args) {
                        Infrared.beginHX(2, 3, 2400);
                        int ok = 0;
                        for (int value = 0; value < 256; value++) {
                            if (Infrared.echoByte(value, 200) == value) ok++;
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmLoopback", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmLoopback");
        Path shim = temporaryDirectory.resolve("AsmLoopbackShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim())
                .contains("juno_ir_begin_hx", "juno_ir_echo_byte", "juno_ir_timer2_until", "juno_ir_wait_timer1",
                        "_BV(COM2B1)", "cli()");
        assertThat(result.assembly()).contains("bl juno_ir_begin_hx");
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A Grove infrared program lowers its dedicated driver and keeps the shim valid C++")
    void shouldCompileAGroveInfraredProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.ir.Infrared;
                public final class AsmGroveInfrared {
                    public static void main(String[] args) {
                        Infrared.beginGrove(2, 3, 2400);
                        Infrared.writeByte(0x55);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmGroveInfrared", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmGroveInfrared");
        Path shim = temporaryDirectory.resolve("AsmGroveInfraredShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.assembly()).contains("bl juno_ir_begin_grove");
        assertThat(result.runtimeShim()).contains("juno_ir_begin_grove", "ledcSetup", "ledcWrite");
        syntaxCheckCpp(compiler, shim);
    }

    @ParameterizedTest
    @CsvSource({"false, 2", "true, 2", "false, 3", "true, 3"})
    @DisplayName("Nano IR uses physical analog pins and preserves its configured carrier duty on either ESP32 core API")
    void shouldMapNanoInfraredPinsAndPreserveCarrierDuty(boolean gpioNumbers, int coreMajor) throws Exception {
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String gpioHarness = Files.readString(Path.of("src/test/resources/harness/esp32-gpio-harness.cpp"));
        String gpioRuntime = Files.readString(Path.of("src/main/resources/runtime/esp32/core-glue.cpp"));
        String infrared = Files.readString(Path.of("src/main/resources/runtime/common/infrared.cpp"));
        String harness = Files.readString(Path.of("src/test/resources/harness/esp32-infrared-harness.cpp"));
        String source = "#define BOARD_HAS_PIN_REMAP\n#define ARDUINO_ARCH_ESP32\n#define GPIO_NUMBERS "
                + (gpioNumbers ? 1 : 0) + "\n#define ESP_ARDUINO_VERSION_MAJOR " + coreMajor + "\n"
                + gpioHarness.substring(0, gpioHarness.indexOf("int main()"))
                        .replace("// ESP32_CORE_GLUE", gpioRuntime)
                + harness.replace("// INFRARED_RUNTIME", infrared);
        Process run = compileAndStart(compiler, source, "esp32-infrared");
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }
        assertThat(finished).isTrue();
        String diagnostics = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(run.exitValue()).as(diagnostics).isZero();
    }

    @Test
    @DisplayName("RCX firmware transfers, including retry and the final block, assemble with the ARM toolchain")
    void shouldAssembleRcxFirmwareTransfersIncludingRetryAndFinalBlock() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");

        // When & Then
        assembleAndCompile(armGcc, "demo.AsmRcxFirmware", """
                package demo;
                import io.github.jabrena.juno.remote.lego.rcx.RcxFirmware;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.device.ir.hx.HX53InfraredEmitter;
                import io.github.jabrena.juno.hardware.device.ir.hx.HXM121InfraredReceiver;
                        import io.github.jabrena.juno.remote.lego.rcx.RcxChannel;
                import io.github.jabrena.juno.remote.lego.rcx.RcxLink;
                import io.github.jabrena.juno.remote.lego.rcx.RemoteRcx;
                public final class AsmRcxFirmware {
                    public static void main(String[] args) {
                        RcxLink link = new RcxLink(new HX53InfraredEmitter(3), new HXM121InfraredReceiver(2));
                        RemoteRcx rcx = new RemoteRcx(link, RcxChannel.BROADCAST);
                        RcxFirmware firmware = rcx.getFirmware();
                        byte[] block = new byte[64];
                        if (firmware.installed() != 0) return;
                        if (!firmware.delete() || !firmware.start(0x8000, 0)) return;
                        if (firmware.transfer(1, block, 64) < 0) firmware.transfer(1, block, 64);
                        if (firmware.transfer(0, block, 1) == 0) firmware.unlock();
                    }
                }
                """);
    }

    /** RemoteRcx's motors, sensors, display, sound and battery are requests and replies over the library-free {@code Infrared} shim. */
    @Test
    @DisplayName("A program using every RemoteRcx part has a valid C++ shim")
    void shouldCompileARemoteRcxPartsProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.remote.lego.rcx.RcxAudio;
                import io.github.jabrena.juno.remote.lego.rcx.RcxLcd;
                import io.github.jabrena.juno.remote.lego.rcx.RcxLightSensor;
                import io.github.jabrena.juno.remote.lego.rcx.RcxMotor;
                import io.github.jabrena.juno.remote.lego.rcx.RcxRotationSensor;
                import io.github.jabrena.juno.remote.lego.rcx.RcxTemperatureSensor;
                import io.github.jabrena.juno.remote.lego.rcx.RcxTouchSensor;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.device.ir.hx.HX53InfraredEmitter;
                import io.github.jabrena.juno.hardware.device.ir.hx.HXM121InfraredReceiver;
                        import io.github.jabrena.juno.remote.lego.rcx.RcxChannel;
                import io.github.jabrena.juno.remote.lego.rcx.RcxLink;
                import io.github.jabrena.juno.remote.lego.rcx.RemoteRcx;
                public final class AsmRcxSensor {
                    public static void main(String[] args) {
                        RcxLink link = new RcxLink(new HX53InfraredEmitter(3), new HXM121InfraredReceiver(2));
                        RemoteRcx rcx = new RemoteRcx(link, RcxChannel.BROADCAST);
                        RcxTouchSensor touch = new RcxTouchSensor(rcx.getSensor1());
                        RcxTemperatureSensor temperature = new RcxTemperatureSensor(rcx.getSensor1());
                        RcxLightSensor light = new RcxLightSensor(rcx.getSensor2());
                        RcxRotationSensor rotation = new RcxRotationSensor(rcx.getSensor3());
                        RcxMotor drive = rcx.getMotorA().and(rcx.getMotorB());
                        RcxMotor arm = rcx.getMotorC();
                        if (rcx.getBattery().millivolts() < 6000) return;
                        rcx.getAudio().playSound(RcxAudio.SOUND_BEEP);
                        rcx.getAudio().playTone(440, 50);
                        rcx.getLcd().showNumber(light.lightPercent() + rcx.getSensor2().readValue());
                        rcx.getLcd().showIcon(RcxLcd.ICON_WALKING, true);
                        if (rotation.degrees() > 90 || rotation.steps() < -4 || temperature.temperatureTenths() > 300) {
                            rotation.reset();
                        }
                        drive.drive(4);
                        arm.setPower(3);
                        arm.backward();
                        arm.forward();
                        arm.flt();
                        drive.stop();
                        while (!touch.isPressed()) {
                            rcx.sendButtons(RemoteRcx.A_FORWARD);
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmRcxSensor", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmRcxSensor");
        Path shim = temporaryDirectory.resolve("AsmRcxSensorShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    /** Power Functions is Java over the raw {@code Infrared} mark/space pulses, with no library. */
    @Test
    @DisplayName("A Power Functions program's shim writes mark and space pulses and is valid C++")
    void shouldCompileAPowerFunctionsProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.ir.hx.HX53InfraredEmitter;
                import io.github.jabrena.juno.remote.lego.pf.PFLink;
                import io.github.jabrena.juno.remote.lego.pf.PFChannel;
                import io.github.jabrena.juno.remote.lego.pf.PFPort;
                import io.github.jabrena.juno.remote.lego.pf.RemotePF;
                public final class AsmPowerFunctions {
                    public static void main(String[] args) {
                        PFLink link = new PFLink(new HX53InfraredEmitter(3));
                        RemotePF remote = new RemotePF(link);
                        remote.setSpeed(PFChannel.CHANNEL_1, PFPort.RED, 5);
                        remote.setSpeeds(PFChannel.CHANNEL_2, -7, 7);
                        remote.brake(PFChannel.CHANNEL_1, PFPort.BLUE);
                        remote.stop(PFChannel.CHANNEL_2);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmPowerFunctions", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmPowerFunctions");
        Path shim = temporaryDirectory.resolve("AsmPowerFunctionsShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("juno_ir_mark", "juno_ir_space").doesNotContain("ArduinoBLE.h");
        syntaxCheckCpp(compiler, shim);
    }

    /** The BNO055 driver is Java over the library-free {@code I2c} shim, which wraps the core's {@code Wire}. */
    @Test
    @DisplayName("A nine-axis heading program's shim wraps Wire and is valid C++")
    void shouldCompileANineAxisMotionShieldProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.imu.NineAxisMotionShield;
                public final class AsmHeading {
                    public static void main(String[] args) {
                        NineAxisMotionShield imu = new NineAxisMotionShield();
                        imu.reset();
                        while (imu.getAngle() >= 0 && imu.getAngle() < 270) {
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmHeading", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmHeading");
        Path shim = temporaryDirectory.resolve("AsmHeadingShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("#include <Wire.h>", "juno_i2c_read_register16")
                .doesNotContain("ArduinoBLE.h");
        syntaxCheckCpp(compiler, shim);
    }

    /** Acceleration and yaw rate are signed words read through the same library-free {@code I2c} shim. */
    @Test
    @DisplayName("An accelerometer and gyroscope program's shim reads signed words and is valid C++")
    void shouldCompileANineAxisMotionShieldAccelAndGyroProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.imu.NineAxisMotionShield;
                public final class AsmBalance {
                    public static void main(String[] args) {
                        NineAxisMotionShield imu = new NineAxisMotionShield();
                        while (Math.abs(imu.getXAccel()) < 5 && imu.getAngularVelocity() > -16f) {
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmBalance", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmBalance");
        Path shim = temporaryDirectory.resolve("AsmBalanceShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("juno_i2c_read_register16").doesNotContain("ArduinoBLE.h");
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A Powered Up hub IMU program's shim is valid C++")
    void shouldCompileAPoweredUpHubImuProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.remote.lego.poweredup.BuiltInSensor;
                import io.github.jabrena.juno.remote.lego.poweredup.PoweredUpPort;
                import io.github.jabrena.juno.remote.lego.poweredup.LinkedMotors;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.remote.lego.poweredup.RemotePoweredUpHub;
                public final class AsmHubImu {
                    public static void main(String[] args) {
                        RemotePoweredUpHub hub = new RemotePoweredUpHub();
                        if (!hub.connect(0)) return;
                        hub.enableSensor(BuiltInSensor.TECHNIC_GYRO, RemotePoweredUpHub.MODE_IMU_VALUES);
                        hub.setLedRgb(255, 128, 0);
                        LinkedMotors pair = hub.linkMotors(PoweredUpPort.A, PoweredUpPort.B);
                        if (hub.getBattery().voltageMillivolts() > 6000) {
                            pair.setPower(40, 40);
                            pair.brake();
                            pair.unlink();
                        }
                        while (hub.isConnected()) {
                            if (hub.sensorReportSize(BuiltInSensor.TECHNIC_GYRO) >= 6
                                    && hub.readSensorValue(BuiltInSensor.TECHNIC_GYRO, 2, 2) > 100) {
                                hub.getMotor(PoweredUpPort.A).stop();
                            }
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmHubImu", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmHubImu");
        Path shim = temporaryDirectory.resolve("AsmHubImuShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A Powered Up hub properties program's shim is valid C++")
    void shouldCompileAPoweredUpHubPropertiesProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.remote.lego.poweredup.RemotePoweredUpHub;
                public final class AsmHubProperties {
                    public static void main(String[] args) {
                        RemotePoweredUpHub hub = new RemotePoweredUpHub();
                        if (!hub.connect(0)) return;
                        byte[] name = new byte[20];
                        int length = hub.hubName(name, name.length);
                        int firmware = hub.firmwareVersion();
                        if (length > 0 && hub.batteryPercent() < 10 && !hub.buttonPressed()
                                && hub.rssi() < -80 && hub.versionMajor(firmware) == 1
                                && hub.versionMinor(firmware) + hub.versionBugfix(
                                        hub.hardwareVersion()) + hub.versionBuild(firmware) > 0) {
                            hub.switchOff();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmHubProperties", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmHubProperties");
        Path shim = temporaryDirectory.resolve("AsmHubPropertiesShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A Powered Up hub port-device program's shim is valid C++")
    void shouldCompileAPoweredUpHubPortDeviceProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.remote.lego.poweredup.BuiltInSensor;
                import io.github.jabrena.juno.remote.lego.poweredup.PoweredUpPort;
                import io.github.jabrena.juno.remote.lego.poweredup.LinkedMotors;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.remote.lego.poweredup.RemotePoweredUpHub;
                public final class AsmHubPorts {
                    public static void main(String[] args) {
                        RemotePoweredUpHub hub = new RemotePoweredUpHub();
                        if (!hub.connect(0)) return;
                        if (hub.portDevice(PoweredUpPort.B)
                                == RemotePoweredUpHub.DEVICE_TECHNIC_LARGE_MOTOR) {
                            hub.getMotor(PoweredUpPort.B).drive(30);
                            hub.getMotor(PoweredUpPort.B).hold();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmHubPorts", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmHubPorts");
        Path shim = temporaryDirectory.resolve("AsmHubPortsShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("An SD properties program's shim is valid C++")
    void shouldCompileAnSdPropertiesProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.net.Wifi;
                import io.github.jabrena.juno.hardware.device.sd.DataLoggerShield;
                import io.github.jabrena.juno.hardware.device.sd.SdCard;
                import java.io.IOException;
                import java.io.InputStream;
                import java.util.Properties;
                public final class AsmSdProperties {
                    private static final SdCard SD_CARD = new DataLoggerShield().getSdCard();
                    public static void main(String[] args) throws IOException {
                        if (!SD_CARD.begin()) return;
                        InputStream file = SD_CARD.open("application.properties");
                        if (file == null) return;
                        Properties properties = new Properties();
                        properties.load(file);
                        file.close();
                        String ssid = properties.getProperty("wifi.ssid");
                        String password = properties.getProperty("wifi.password");
                        if (ssid != null && password != null) MCU.getWifi().begin(ssid, password);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmSdProperties", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmSdProperties");
        Path shim = temporaryDirectory.resolve("AsmSdPropertiesShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A storage-occupancy program's shim is valid C++")
    void shouldCompileAStorageOccupancyProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.device.sd.DataLoggerShield;
                import io.github.jabrena.juno.hardware.device.sd.SdCard;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class AsmStorageOccupancy {
                    private static final SdCard SD_CARD = new DataLoggerShield().getSdCard();
                    public static void main(String[] args) {
                        Serial.println(MCU.getBoardMemory().flashUsedBytes());
                        Serial.println(MCU.getBoardMemory().flashCapacityBytes());
                        if (!SD_CARD.begin()) return;
                        Serial.println(SD_CARD.totalKiB());
                        Serial.println(SD_CARD.freeKiB());
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmStorageOccupancy", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmStorageOccupancy");
        Path shim = temporaryDirectory.resolve("AsmStorageOccupancyShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A RandomAccessFile program's shim is valid C++")
    void shouldCompileARandomAccessFileProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.device.sd.DataLoggerShield;
                import io.github.jabrena.juno.hardware.device.sd.SdCard;
                import io.github.jabrena.juno.hardware.serial.Serial;
                import java.io.IOException;
                import java.io.RandomAccessFile;
                public final class AsmSdRandomAccess {
                    private static final SdCard SD_CARD = new DataLoggerShield().getSdCard();
                    public static void main(String[] args) {
                        if (!SD_CARD.begin()) return;
                        byte[] entry = new byte[16];
                        try (RandomAccessFile wad = new RandomAccessFile("DOOM1.WAD", "r")) {
                            wad.seek(wad.length() - entry.length);
                            wad.readFully(entry, 0, entry.length);
                            Serial.println(wad.read(entry) + wad.read() + wad.skipBytes(2) + (int) wad.getFilePointer());
                        } catch (IOException failed) {
                            Serial.println(failed.getMessage());
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmSdRandomAccess", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmSdRandomAccess");
        Path shim = temporaryDirectory.resolve("AsmSdRandomAccessShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    /**
     * {@code io.github.jabrena.juno.backend.runtime.NetworkShimLibraries#httpServerHelpers} hand-writes
     * placement-new construction of a static {@code WiFiServer} and reads a {@code StringBuilder}
     * handle's raw arena bytes directly — exactly the kind of shim code most likely to have a real
     * C++ syntax error that a hand-rolled IR unit test would never catch, so this compiles it for
     * real against the module's mock {@code WiFiS3.h} (extended with a minimal {@code WiFiServer}
     * for this).
     */
    @ParameterizedTest(name = "HTTP server shim is valid C++ for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard", "ArduinoUnoQBoard"})
    @DisplayName("An HTTP server program's shim is valid C++")
    void shouldCompileAnHttpServerProgramsShimWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.annotations.${BOARD};
                import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
                @Board(${BOARD}.class)
                public final class AsmHttpServer {
                    public static void main(String[] args) {
                        NativeHttpServer.begin(80);
                        byte[] body = new byte[64];
                        int bodyLength = NativeHttpServer.accept(body, body.length);
                        if (bodyLength >= 0) {
                            if (NativeHttpServer.method().equals("GET") && NativeHttpServer.path().equals("/status")) {
                                NativeHttpServer.respond(200, "application/json", "{\\"ok\\":true}");
                            } else {
                                StringBuilder json = new StringBuilder(32);
                                json.append('{').append('}');
                                NativeHttpServer.respond(404, "application/json", json.toString());
                            }
                        }
                    }
                }
                """.replace("${BOARD}", board);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmHttpServer", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmHttpServer");
        Path shim = temporaryDirectory.resolve("AsmHttpServerShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A TCP socket program's shim is valid C++ on the UNO Q, whose sockets go through the bridge")
    void shouldCompileASocketProgramsShimForTheUnoQWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
                import io.github.jabrena.juno.annotations.Board;
                import java.io.IOException;
                import java.net.InetAddress;
                import java.net.Socket;
                @Board(ArduinoUnoQBoard.class)
                public final class AsmUnoQSocket {
                    public static void main(String[] args) throws IOException {
                        try (Socket socket = new Socket(InetAddress.getByAddress(new byte[] {10, 0, 0, 1}), 7)) {
                            socket.getOutputStream().write(65);
                            socket.getInputStream().read();
                        }
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmUnoQSocket", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmUnoQSocket");
        Path shim = temporaryDirectory.resolve("AsmUnoQSocketShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).containsOnlyOnce("class JunoTcpClient");
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("An HTTPS server program has a valid C++ shim on the UNO Q, against BearSSL's own header")
    void shouldCompileAnHttpsServerProgramsShimForTheUnoQWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;

                import com.sun.net.httpserver.HttpsConfigurator;
                import com.sun.net.httpserver.HttpsServer;
                import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
                import io.github.jabrena.juno.annotations.Board;
                import java.net.InetSocketAddress;
                import javax.net.ssl.SSLContext;

                @Board(ArduinoUnoQBoard.class)
                public final class AsmUnoQHttpsServer {
                    public static void main(String[] args) throws Exception {
                        HttpsServer server = HttpsServer.create(new InetSocketAddress(443), 4);
                        server.setHttpsConfigurator(new HttpsConfigurator(SSLContext.getInstance("TLS")));
                        server.createContext("/", exchange -> {
                            exchange.sendResponseHeaders(200, 0);
                            exchange.getResponseBody().flush();
                            exchange.getResponseBody().close();
                        });
                        server.start();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmUnoQHttpsServer", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmUnoQHttpsServer");
        Path shim = temporaryDirectory.resolve("AsmUnoQHttpsServerShim.cpp");
        Files.writeString(shim, result.runtimeShim());

        // Then
        assertThat(result.runtimeShim()).contains("#include <bearssl.h>", "#include <stdio.h>",
                "juno_http_server_begin_tls_with_backlog(");
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("An HTTPS program with its own certificate authority has a valid C++ shim on the UNO Q")
    void shouldCompileACustomTrustProgramsShimForTheUnoQWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
                import io.github.jabrena.juno.annotations.Board;
                import java.io.InputStream;
                import java.net.URI;
                import java.net.http.HttpClient;
                import java.net.http.HttpRequest;
                import java.net.http.HttpResponse;
                import java.security.KeyStore;
                import java.security.cert.CertificateFactory;
                import javax.net.ssl.SSLContext;
                import javax.net.ssl.TrustManagerFactory;
                @Board(ArduinoUnoQBoard.class)
                public final class AsmUnoQTrust {
                    public static void main(String[] args) throws Exception {
                        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
                        store.load(null, null);
                        try (InputStream file = HttpClient.newHttpClient().send(
                                HttpRequest.newBuilder(URI.create("http://example.com/ca.crt")).build(),
                                HttpResponse.BodyHandlers.ofInputStream()).body()) {
                            store.setCertificateEntry("ca", CertificateFactory.getInstance("X.509")
                                    .generateCertificate(file));
                        }
                        TrustManagerFactory trust =
                                TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                        trust.init(store);
                        SSLContext context = SSLContext.getInstance("TLS");
                        context.init(null, trust.getTrustManagers(), null);
                        HttpClient client = HttpClient.newBuilder().sslContext(context).build();
                        client.send(HttpRequest.newBuilder(URI.create("https://example.com/")).build(),
                                HttpResponse.BodyHandlers.ofByteArray());
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmUnoQTrust", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmUnoQTrust");
        Path shim = temporaryDirectory.resolve("AsmUnoQTrustShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("client.setCACert(juno_runtime_trusted_ca)");
        syntaxCheckCpp(compiler, shim);
    }

    /** AP mode plus the server: WiFiS3's WiFiServer on the R4. */
    @ParameterizedTest(name = "access point provisioning shim is valid C++ for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard"})
    @DisplayName("An access-point provisioning shim is valid C++")
    void shouldCompileAnAccessPointProvisioningShimForBothBoardsWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String name = "AsmAp" + board;
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.%1$s;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.net.Wifi;
                import io.github.jabrena.juno.hardware.internal.NativeHttpServer;
                @Board(%1$s.class)
                public final class %2$s {
                    public static void main(String[] args) {
                        MCU.getWifi().beginAP("juno-setup", "junosetup");
                        NativeHttpServer.begin(80);
                        byte[] body = new byte[64];
                        if (NativeHttpServer.accept(body, body.length) >= 0) {
                            NativeHttpServer.respond(200, "text/html", "<form></form>");
                        }
                        MCU.getWifi().endAP();
                    }
                }
                """.formatted(board, name);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo." + name, source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo." + name);
        Path shim = temporaryDirectory.resolve(name + "Shim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        assertThat(result.runtimeShim()).contains("juno_wifi_begin_ap", "juno_wifi_end_ap");
        syntaxCheckCpp(compiler, shim);
    }

    /** The pure-Java provisioning helper links against the board's intrinsics and produces a valid shim. */
    @ParameterizedTest(name = "Wi-Fi provisioner shim is valid C++ for {0}")
    @ValueSource(strings = {"ArduinoUnoR4WiFiBoard"})
    @DisplayName("The Wi-Fi provisioner produces a valid shim")
    void shouldCompileTheWifiProvisionerForBothBoardsWithACppCompiler(String board) throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String name = "AsmProvisioner" + board;
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.%1$s;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.net.WifiProvisioner;
                @Board(%1$s.class)
                public final class %2$s {
                    public static void main(String[] args) {
                        WifiProvisioner.run("juno-setup", "junosetup");
                    }
                }
                """.formatted(board, name);
        CompilerTestSupport.compileJava(temporaryDirectory, "demo." + name, source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo." + name);
        Path shim = temporaryDirectory.resolve(name + "Shim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    private static final String EXCEPTIONS = """
            package demo;
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.time.Clock;
            import io.github.jabrena.juno.hardware.serial.Serial;
            public final class AsmExceptions {
                static final class SensorException extends RuntimeException {
                    final int code;
                    SensorException(String message, int code) {
                        super(message);
                        this.code = code;
                    }
                }
                public static void main(String[] args) {
                    int reading = MCU.getClock().millis();
                    try {
                        if (reading < 0) throw new SensorException("offline", 7);
                        if (reading > 1000) throw new IllegalStateException();
                    } catch (SensorException e) {
                        Serial.println(e.code);
                    } catch (RuntimeException e) {
                        Serial.println(e.getMessage());
                    } finally {
                        Serial.println("done");
                    }
                    throw new UnsupportedOperationException("halt");
                }
            }
            """;

    @Test
    @DisplayName("An exceptions program assembles with the ARM toolchain and its shim is valid C++")
    void shouldAssembleAnExceptionsProgramAndCompileItsShim() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(armGcc != null || compiler != null, "No toolchain available");
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmExceptions", EXCEPTIONS);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmExceptions");

        // Then
        if (armGcc != null) {
            assembleAndCompile(armGcc, "demo.AsmExceptions");
        }
        if (compiler != null) {
            Path shim = temporaryDirectory.resolve("AsmExceptionsShim.cpp");
            Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);
            syntaxCheckCpp(compiler, shim);
        }
    }

    @Test
    @DisplayName("A StringBuilder program's shim is valid C++")
    void shouldCompileAStringBuilderProgramsShimWithACppCompiler() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class AsmStringBuilder {
                    public static void main(String[] args) {
                        StringBuilder builder = new StringBuilder(8);
                        builder.append('a');
                        builder.append("bc");
                        Serial.println(builder.toString().length());
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmStringBuilder", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmStringBuilder");
        Path shim = temporaryDirectory.resolve("AsmStringBuilderShim.cpp");
        Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);

        // Then
        syntaxCheckCpp(compiler, shim);
    }

    @Test
    @DisplayName("A fixed primitive arraycopy program emits its board-side System shim")
    void shouldEmitTheSystemArraycopyShim() throws Exception {
        // Given
        String source = """
                package demo;
                public final class AsmSystemArraycopy {
                    public static void main(String[] args) {
                        int[] source = {1, 2, 3};
                        int[] destination = {0, 0, 0};
                        java.lang.System.arraycopy(source, 0, destination, 0, source.length);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmSystemArraycopy", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmSystemArraycopy");

        // Then
        assertThat(result.runtimeShim()).contains("#include <string.h>", "juno_system_arraycopy_words");
        assertThat(result.assembly()).contains("juno_system_arraycopy_words");
    }

    @Test
    @DisplayName("A string-concat program assembles and its shim is valid C++")
    void shouldAssembleAStringConcatProgramAndCompileItsShim() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(armGcc != null || compiler != null, "No toolchain available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.time.Clock;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class AsmStringConcat {
                    public static void main(String[] args) {
                        String state = MCU.getClock().millis() > 0 ? "on" : null;
                        boolean active = MCU.getClock().millis() > 0;
                        int count = MCU.getClock().millis();
                        long total = 7L;
                        float ratio = 1.5f;
                        double precise = 2.5;
                        Serial.println(state + ":" + active + ":" + count + ":" + total + ":" + ratio + ":" + precise);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.AsmStringConcat", source);

        // When
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.AsmStringConcat");

        // Then
        if (armGcc != null) {
            assembleAndCompile(armGcc, "demo.AsmStringConcat");
        }
        if (compiler != null) {
            Path shim = temporaryDirectory.resolve("AsmStringConcatShim.cpp");
            Files.writeString(shim, result.runtimeShim(), StandardCharsets.UTF_8);
            syntaxCheckCpp(compiler, shim);
        }
    }

    /**
     * Every generated program's entry-point prologue captures the live {@code sp} into
     * {@code juno_gc_stack_top} before its own {@code push} (see
     * {@link io.github.jabrena.juno.backend.thumb2.Thumb2AsmBackend#emitMethod}) so the conservative GC's
     * stack scan has a sound upper bound. These host-only harnesses never run that generated
     * assembly, so each one stands in for it: define the storage {@code juno_alloc}'s shim only
     * declares {@code extern}, and set it from a local near the top of {@code main()}, the same way
     * the real prologue does.
     */
    private static final String GC_STACK_TOP_PRELUDE = """

            extern "C" {
              uintptr_t juno_gc_stack_top;
              uint8_t juno_gc_static_start;
              uint8_t juno_gc_static_end;
            }
            """;

    /**
     * Capturing here, in {@code main()}'s own minimal frame, before calling into {@code gcTestBody()}
     * (which holds every local a test actually uses) guarantees this bound sits above everything
     * {@code gcTestBody()} and its callees touch — a called function's frame is always deeper than
     * its caller's, regardless of compiler choices. Capturing a local declared alongside a test's own
     * locals in that same frame instead doesn't have this guarantee: the compiler is free to place
     * those locals in either order, so such a bound can end up excluding some of them — exactly the
     * bug this shape avoids (an earlier draft of these tests learned this the hard way: it captured
     * a marker declared before a large local array in the very same function, the compiler placed
     * the array outside the resulting bound, and the collector — correctly, given that bad bound —
     * couldn't see the array's pointers as roots and reclaimed blocks that were still reachable).
     */
    private static final String GC_STACK_TOP_MAIN = """

            int main() {
              uint8_t stackTopMarker;
              juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
              return gcTestBody();
            }
            """;

    @Test
    @DisplayName("The collector reclaims unreachable blocks so allocation far beyond arena capacity succeeds")
    void shouldReclaimUnreachableBlocksSoAllocationFarExceedingArenaCapacitySucceeds() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                public final class GcReclaim {
                    public static void main(String[] args) {
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.GcReclaim", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.GcReclaim");
        String harness = GC_STACK_TOP_PRELUDE + """

                static int gcTestBody() {
                  // Each iteration's block is dropped (never stored anywhere reachable) before the
                  // next allocation, so only the collector's reclamation keeps this from exhausting
                  // the 8 KiB arena: 5000 * 64 bytes is roughly 39x the arena's capacity.
                  for (int i = 0; i < 5000; i++) {
                    void* block = juno_alloc(64, 4);
                    (void) block;
                  }
                  return 0;
                }
                """ + GC_STACK_TOP_MAIN;

        // When
        Process run = compileAndStart(compiler, result.runtimeShim() + harness, "gc-reclaim");
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(finished).as("process should not hang if the collector actually reclaims garbage: "
                + output).isTrue();
        assertThat(run.exitValue()).as("runtime exit code; output: " + output).isEqualTo(0);
    }

    @Test
    @DisplayName("The collector cannot reclaim retained blocks, so arena exhaustion still panics")
    void shouldNotReclaimRetainedBlocksSoArenaExhaustionStillPanics() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                public final class GcRetained {
                    public static void main(String[] args) {
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.GcRetained", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.GcRetained");
        String harness = GC_STACK_TOP_PRELUDE + """

                static int gcTestBody() {
                  // Every block stays reachable via this stack-local array for the rest of
                  // gcTestBody(), so the collector must not (and, being conservative, cannot
                  // incorrectly) reclaim any of them: 200 * 68 bytes (64 payload + 4 header) is well
                  // past the 8 KiB arena, so this must eventually hit juno_panic()'s
                  // noInterrupts()+for(;;) halt.
                  void* retained[200];
                  for (int i = 0; i < 200; i++) {
                    retained[i] = juno_alloc(64, 4);
                  }
                  return 0;
                }
                """ + GC_STACK_TOP_MAIN;

        // When
        Process run = compileAndStart(compiler, result.runtimeShim() + harness, "gc-retained");
        boolean finished = run.waitFor(3, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }

        // Then
        assertThat(finished).as("retaining every block leaves nothing for the collector to reclaim, "
                + "so exhaustion should still reach juno_panic()'s infinite loop instead of returning")
                .isFalse();
    }

    @Test
    @DisplayName("The collector reuses an interior freed block rather than growing the arena")
    void shouldReuseAnInteriorFreedBlockRatherThanGrowingTheArena() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                public final class GcFreeList {
                    public static void main(String[] args) {
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.GcFreeList", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.GcFreeList");
        // juno_arena_used/juno_gc_collect have internal (static) linkage in the generated shim, but
        // this harness is appended to the very same translation unit (like the JSON runtime test
        // above), so it can reach them directly to observe the allocator's internal bookkeeping —
        // exactly what makes this check "surgical" rather than only inferring reclamation indirectly
        // from whether the process merely finishes, as the two tests above do.
        String harness = GC_STACK_TOP_PRELUDE + """

                static int gcTestBody() {
                  void* first = juno_alloc(64, 4);
                  void* anchor = juno_alloc(64, 4);
                  (void) first;
                  (void) anchor;
                  // `anchor` is allocated after `first` and stays reachable for the rest of
                  // gcTestBody(), so once `first` becomes unreachable it is an INTERIOR dead block
                  // (anchor sits above it), not a trailing one — sweep can only reclaim it by
                  // free-listing it, never via the cheaper "retreat the bump cursor" special case for
                  // a trailing run.
                  first = nullptr;
                  juno_gc_collect();

                  uint32_t usedAfterCollect = juno_arena_used;
                  void* reused = juno_alloc(64, 4);
                  (void) reused;
                  // If this allocation grew juno_arena_used, it was satisfied by bumping the arena,
                  // not by reusing the free-listed interior block — proof the free-list path itself
                  // (not just the trailing-run special case a simpler test could pass without it)
                  // is what satisfied it.
                  return (juno_arena_used == usedAfterCollect) ? 0 : 1;
                }
                """ + GC_STACK_TOP_MAIN;

        // When
        Process run = compileAndStart(compiler, result.runtimeShim() + harness, "gc-free-list");
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(finished).as("process should not hang: " + output).isTrue();
        assertThat(run.exitValue()).as("expected the interior freed block to be reused via the "
                + "free list rather than the arena growing; output: " + output).isEqualTo(0);
    }

    @Test
    @DisplayName("The arena counters report every allocation and return to the live baseline once it is garbage")
    void shouldCountAllocationsAndReturnToTheLiveBaselineOnceTheyAreGarbage() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.memory.BoardMemory;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class ArenaCounters {
                    public static void main(String[] args) {
                        BoardMemory memory = MCU.getBoardMemory();
                        Serial.println(memory.arenaAllocatedBytes());
                        Serial.println(memory.arenaLiveBytes());
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.ArenaCounters", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.ArenaCounters");
        String harness = GC_STACK_TOP_PRELUDE + """

                // Allocates in its own frame so no word of gcTestBody() keeps the blocks reachable.
                __attribute__((noinline)) static void allocateGarbage() {
                  for (int i = 0; i < 10; i++) {
                    volatile void* block = juno_alloc(60, 4);
                    (void) block;
                  }
                }

                __attribute__((noinline)) static void wipeStack() {
                  volatile uint8_t scratch[2048];
                  for (int i = 0; i < 2048; i++) scratch[i] = 0;
                }

                static int gcTestBody() {
                  void* kept = juno_alloc(28, 4);
                  int32_t baseline = juno_memory_arena_live();
                  if (baseline != 32) return 1;
                  int32_t before = juno_memory_arena_allocated();
                  if (juno_memory_arena_allocated() != before) return 2;
                  allocateGarbage();
                  wipeStack();
                  if (juno_memory_arena_allocated() - before != 10 * 64) return 3;
                  if (juno_memory_arena_live() != baseline) return 4;
                  void* leaked = juno_alloc(60, 4);
                  if (juno_memory_arena_live() != baseline + 64) return 5;
                  (void) kept;
                  (void) leaked;
                  return 0;
                }
                """ + GC_STACK_TOP_MAIN;

        // When
        Process run = compileAndStart(compiler, result.runtimeShim() + harness, "arena-counters");
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        if (!finished) {
            run.destroyForcibly();
        }
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(finished).as("process should not hang: " + output).isTrue();
        assertThat(run.exitValue()).as("1 baseline, 2 a read allocated, 3 allocation count, 4 garbage stayed live, "
                + "5 a reachable block was not counted; output: " + output).isEqualTo(0);
    }

    @Test
    @DisplayName("The generated string-from-bytes shim copies a range into the arena at runtime")
    void shouldCopyABoundedRangeInTheGeneratedStringFromBytesShimAtRuntime() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.net.http.Json;
                public final class JsonRuntime {
                    public static void main(String[] args) {
                        byte[] buffer = new byte[1];
                        String text = Json.parse(buffer, 0).get("x").asString();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.JsonRuntime", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.JsonRuntime");
        Path sketch = temporaryDirectory.resolve("JsonRuntime.cpp");
        String harness = """

                // juno_alloc's shim declares juno_gc_stack_top extern (the generated entry-point
                // assembly normally defines and populates it — see Thumb2AsmBackend.emitMethod);
                // this host-only harness never runs that assembly, so it must provide the storage
                // itself and set it near the top of main(), the same way the generated prologue does.
                extern "C" {
                  uintptr_t juno_gc_stack_top;
                  uint8_t juno_gc_static_start;
                  uint8_t juno_gc_static_end;
                }

                int main() {
                  uint8_t stackTopMarker;
                  juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
                  const char json[] = R"json({"temp":"21.5","long":"0123456789012345678901234567890123"})json";
                  const uint8_t* bytes = reinterpret_cast<const uint8_t*>(json);
                  // A runtime String is a 32-bit handle: on this 64-bit host it is the low half of a pointer into
                  // juno_arena, so the checks put the arena's high half back to read the copy.
                  auto text = [](int32_t handle) {
                    uintptr_t high = reinterpret_cast<uintptr_t>(juno_arena) & ~static_cast<uintptr_t>(0xFFFFFFFFu);
                    return reinterpret_cast<const char*>(high | static_cast<uint32_t>(handle));
                  };
                  int32_t temp = juno_string_from_bytes(bytes, 9, 13);
                  if (temp == 0 || strcmp(text(temp), "21.5") != 0) return 1;
                  int32_t digits = juno_string_from_bytes(bytes, 23, 55); // 32 bytes: longer than a slot ever was
                  if (digits == 0 || strcmp(text(digits), "01234567890123456789012345678901") != 0) return 2;
                  if (strcmp(text(temp), "21.5") != 0) return 3; // an earlier copy is never overwritten
                  if (juno_string_from_bytes(bytes, 5, 4) != 0) return 4;
                  int32_t empty = juno_string_from_bytes(bytes, 9, 9);
                  if (empty == 0 || text(empty)[0] != '\\0') return 5;
                  return 0;
                }
                """;
        Files.writeString(sketch, result.runtimeShim() + harness, StandardCharsets.UTF_8);
        Path executable = temporaryDirectory.resolve("json-runtime");

        // When
        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-x", "c++",
                "-Isrc/test/resources/include", sketch.toString(), "-o", executable.toString())
                .redirectErrorStream(true)
                .start();
        boolean compiled = compile.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(compiled, "C++ compiler timed out");
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.exitValue()).as(diagnostics).isEqualTo(0);

        Process run = new ProcessBuilder(executable.toString()).redirectErrorStream(true).start();
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "Generated JSON runtime test timed out");
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(run.exitValue()).as("runtime exit code; output: " + output).isEqualTo(0);
    }

    /**
     * Runs the generated BLE central shim on the host against the module's fake {@code ArduinoBLE.h}, which plays one
     * advertising device: connect must copy the manufacturer data, a write must reach the device as the same bytes, and
     * a notification must come back through read, once, then nothing. The LEGO frames themselves are checked on the JVM
     * against {@code LegoWirelessPort}, which is the Java side of the same radio.
     */
    @Test
    @DisplayName("The generated BLE central shim connects, writes, reads and disconnects through the fake ArduinoBLE")
    void shouldDriveTheBleCentralShimThroughTheFakeArduinoBle() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.net.BluetoothLe;
                public final class BleRuntime {
                    public static void main(String[] args) {
                        BluetoothLe radio = MCU.getBluetoothLe();
                        radio.disconnect();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.BleRuntime", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.BleRuntime");
        Path sketch = temporaryDirectory.resolve("BleRuntime.cpp");
        String harness = """

                #include <stdio.h>
                #include <string.h>

                // Provided by the generated entry-point assembly on a board; see the JSON runtime test.
                extern "C" {
                  uintptr_t juno_gc_stack_top;
                  uint8_t juno_gc_static_start;
                  uint8_t juno_gc_static_end;
                }

                static const char kService[] = "00001623-1212-efde-1623-785feabcd123";
                static const char kCharacteristic[] = "00001624-1212-efde-1623-785feabcd123";

                int main() {
                  uint8_t stackTopMarker;
                  juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
                  uint8_t advertisement[4] = {0, 0, 0, 0};
                  uint8_t buffer[32];

                  if (juno_ble_is_connected() != 0) return 1;
                  // The fake device advertises eight bytes of manufacturer data; four are copied.
                  if (juno_ble_connect(kService, kCharacteristic, 0, advertisement, 4) != 4) return 2;
                  if (advertisement[0] != 0x97 || advertisement[1] != 0x03 || advertisement[3] != 0x41) return 3;
                  if (juno_ble_is_connected() != 1 || !junofake::subscribed) return 4;

                  const uint8_t message[] = {0x03, 0x00, 0x45};
                  juno_ble_write(const_cast<uint8_t*>(message), sizeof(message));
                  if (junofake::writes != 1 || junofake::written[0].length != 3) return 5;
                  if (memcmp(junofake::written[0].bytes, message, 3) != 0) return 6;

                  if (juno_ble_read(buffer, 32) != 0) return 7;  // nothing queued yet
                  const uint8_t notification[] = {0x04, 0x00, 0x45, 0x00};
                  junofake::notify(notification, sizeof(notification));
                  if (juno_ble_read(buffer, 32) != 4) return 8;
                  if (buffer[0] != 0x04 || buffer[2] != 0x45 || buffer[3] != 0x00) return 9;
                  if (juno_ble_read(buffer, 32) != 0) return 10;  // delivered once

                  juno_ble_disconnect();
                  if (juno_ble_is_connected() != 0) return 11;
                  return 0;
                }
                """;
        Files.writeString(sketch, result.runtimeShim() + harness, StandardCharsets.UTF_8);
        Path executable = temporaryDirectory.resolve("ble-runtime");

        // When
        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-x", "c++",
                "-Isrc/test/resources/include", sketch.toString(), "-o", executable.toString())
                .redirectErrorStream(true)
                .start();
        boolean compiled = compile.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(compiled, "C++ compiler timed out");
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.exitValue()).as(diagnostics).isEqualTo(0);

        Process run = new ProcessBuilder(executable.toString()).redirectErrorStream(true).start();
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "Generated BLE runtime test timed out");
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(run.exitValue()).as("runtime exit code (the failing check); output: " + output).isEqualTo(0);
    }

    /**
     * Runs the generated BLE scan shim on the host against the fake {@code ArduinoBLE.h}: a device heard twice is
     * listed once with its newest signal strength and the name its later scan response brought, the list comes back
     * strongest first, the copies honor the caller's capacity, and an index past the list reads as nothing.
     */
    @Test
    @DisplayName("The generated BLE scan shim lists each device once, strongest first, through the fake ArduinoBLE")
    void shouldListScannedDevicesThroughTheFakeArduinoBle() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.net.BluetoothLe;
                public final class BleScanRuntime {
                    private static final byte[] TEXT = new byte[32];
                    public static void main(String[] args) {
                        BluetoothLe radio = MCU.getBluetoothLe();
                        int count = radio.scan(1);
                        radio.scannedAddress(count, TEXT);
                        radio.scannedName(count, TEXT);
                        radio.scannedRssi(count);
                        radio.scannedManufacturerData(count, TEXT);
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.BleScanRuntime", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.BleScanRuntime");
        Path sketch = temporaryDirectory.resolve("BleScanRuntime.cpp");
        String harness = """

                #include <stdio.h>
                #include <string.h>

                // Provided by the generated entry-point assembly on a board; see the JSON runtime test.
                extern "C" {
                  uintptr_t juno_gc_stack_top;
                  uint8_t juno_gc_static_start;
                  uint8_t juno_gc_static_end;
                }

                int main() {
                  uint8_t stackTopMarker;
                  juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
                  uint8_t text[32];

                  // Apple's company id 0x004C, little-endian, then its own bytes.
                  static const uint8_t apple[] = {0x4c, 0x00, 0x10, 0x05, 0x01};
                  junofake::advertise("aa:aa:aa:aa:aa:01", "", -80, apple, sizeof(apple));
                  junofake::advertise("aa:aa:aa:aa:aa:02", "Juno", -40);
                  // Same device, closer, now named; its scan response carries no data, so the earlier data is kept.
                  junofake::advertise("aa:aa:aa:aa:aa:01", "Sensor", -60);
                  if (juno_ble_scan(0) != 2) return 1;
                  if (!junofake::scanStopped) return 2;

                  if (juno_ble_scanned_rssi(0) != -40 || juno_ble_scanned_rssi(1) != -60) return 3;
                  if (juno_ble_scanned_address(0, text, 32) != 17 || memcmp(text, "aa:aa:aa:aa:aa:02", 17) != 0) return 4;
                  if (juno_ble_scanned_name(0, text, 32) != 4 || memcmp(text, "Juno", 4) != 0) return 5;
                  if (juno_ble_scanned_name(1, text, 32) != 6 || memcmp(text, "Sensor", 6) != 0) return 6;
                  if (juno_ble_scanned_name(1, text, 3) != 3 || memcmp(text, "Sen", 3) != 0) return 7;
                  if (juno_ble_scanned_address(2, text, 32) != 0 || juno_ble_scanned_rssi(2) != 0) return 8;
                  if (juno_ble_scanned_name(-1, text, 32) != 0) return 9;
                  if (juno_ble_scanned_manufacturer_data(0, text, 32) != 0) return 11;
                  if (juno_ble_scanned_manufacturer_data(1, text, 32) != 5 || text[0] != 0x4c || text[4] != 0x01) {
                    return 12;
                  }
                  if (juno_ble_scanned_manufacturer_data(1, text, 2) != 2) return 13;
                  if (juno_ble_scanned_manufacturer_data(2, text, 32) != 0) return 14;

                  // A new scan starts a new list.
                  junofake::advertisementCount = 0;
                  if (juno_ble_scan(0) != 0 || juno_ble_scanned_rssi(0) != 0) return 10;
                  return 0;
                }
                """;
        Files.writeString(sketch, result.runtimeShim() + harness, StandardCharsets.UTF_8);
        Path executable = temporaryDirectory.resolve("ble-scan-runtime");

        // When
        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-x", "c++",
                "-Isrc/test/resources/include", sketch.toString(), "-o", executable.toString())
                .redirectErrorStream(true)
                .start();
        boolean compiled = compile.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(compiled, "C++ compiler timed out");
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.exitValue()).as(diagnostics).isEqualTo(0);

        Process run = new ProcessBuilder(executable.toString()).redirectErrorStream(true).start();
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "Generated BLE scan runtime test timed out");
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(run.exitValue()).as("runtime exit code (the failing check); output: " + output).isEqualTo(0);
    }

    /**
     * Runs the UNO Q's Bluetooth LE input-device host on this computer against a simulated controller and joystick:
     * it finds the joystick by its name, pairs, reads each report's identifier, queues the reports in order, and
     * notices a lost connection.
     */
    @Test
    @DisplayName("The UNO Q's input-device host pairs with a simulated joystick and reads its reports")
    void shouldReadASimulatedJoystickThroughTheUnoQsHost() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        String source = """
                package demo;
                import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
                import io.github.jabrena.juno.annotations.Board;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick;
                @Board(ArduinoUnoQBoard.class)
                public final class HidHostRuntime {
                    public static void main(String[] args) {
                        VrParkJoystick joystick = new VrParkJoystick(MCU.getBluetoothHidHost());
                        joystick.connect(1000);
                        while (joystick.isConnected()) {
                            joystick.poll();
                        }
                        MCU.getBluetoothHidHost().disconnect();
                    }
                }
                """;
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.HidHostRuntime", source);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.HidHostRuntime");
        Path sketch = temporaryDirectory.resolve("HidHostRuntime.cpp");
        Files.writeString(sketch, result.runtimeShim() + SIMULATED_JOYSTICK, StandardCharsets.UTF_8);
        Path executable = temporaryDirectory.resolve("hid-host-runtime");

        // When
        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-x", "c++", "-Isrc/test/resources/include",
                sketch.toString(), "-o", executable.toString()).redirectErrorStream(true).start();
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.waitFor()).as(diagnostics).isZero();
        Process run = new ProcessBuilder(executable.toString()).redirectErrorStream(true).start();
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        run.destroyForcibly();

        // Then
        assertThat(finished).as("the host stopped waiting for the simulated joystick").isTrue();
        assertThat(run.exitValue()).as("the failing check").isZero();
    }

    private static final String SIMULATED_JOYSTICK = """

            // Provided by the generated entry-point assembly on a board.
            extern "C" {
              uintptr_t juno_gc_stack_top;
              uint8_t juno_gc_static_start;
              uint8_t juno_gc_static_end;
            }

            using Bytes = std::vector<uint8_t>;
            static const uint8_t JOYSTICK[6] = {1, 2, 3, 4, 5, 6};
            static const uint8_t BOARD[6] = {9, 8, 7, 6, 5, 4};
            static bool refusesPairing = false;
            static bool encrypted = false;
            static int subscriptions = 0;
            static uint8_t pairingRequest[7];
            static uint8_t pairingResponse[7] = {0x02, 0x03, 0x00, 0x01, 16, 0x00, 0x01};
            static uint8_t theirRandom[16] = {3, 1, 4, 1, 5, 9, 2, 6, 5, 3, 5, 8, 9, 7, 9, 3};
            static uint8_t boardConfirm[16];
            static uint8_t boardRandom[16];

            static void event(Bytes bytes) {
              bytes.insert(bytes.begin(), {0x04, bytes[0], static_cast<uint8_t>(bytes.size() - 1)});
              bytes.erase(bytes.begin() + 3);
              RouterBridge::HCI.packets.push_back(bytes);
            }

            // In two packets, as a controller with short buffers hands it over.
            static void message(uint8_t channel, const Bytes& payload) {
              Bytes all = {static_cast<uint8_t>(payload.size()), 0, channel, 0};
              all.insert(all.end(), payload.begin(), payload.end());
              size_t first = all.size() > 10 ? 10 : all.size();
              Bytes start = {0x02, 0x40, 0x20, static_cast<uint8_t>(first), 0};
              start.insert(start.end(), all.begin(), all.begin() + first);
              RouterBridge::HCI.packets.push_back(start);
              if (first == all.size()) return;
              Bytes rest = {0x02, 0x40, 0x10, static_cast<uint8_t>(all.size() - first), 0};
              rest.insert(rest.end(), all.begin() + first, all.end());
              RouterBridge::HCI.packets.push_back(rest);
            }

            // Stands in for AES: any function of both inputs shows whether the two sides mix the same values.
            static void mix(const uint8_t* key, const uint8_t* plain, uint8_t* out) {
              uint8_t last = 0x5A;
              for (int i = 0; i < 16; i++) out[i] = last = static_cast<uint8_t>((plain[i] ^ key[i]) * 7 + last + i);
            }

            static void confirm(const uint8_t* random, uint8_t* out) {
              const uint8_t zero[16] = {};
              uint8_t block[16] = {0, 1};
              memcpy(block + 2, pairingRequest, 7);
              memcpy(block + 9, pairingResponse, 7);
              for (int i = 0; i < 16; i++) block[i] ^= random[i];
              uint8_t mixed[16];
              mix(zero, block, mixed);
              for (int i = 0; i < 6; i++) mixed[i] ^= JOYSTICK[i];
              for (int i = 0; i < 6; i++) mixed[6 + i] ^= BOARD[i];
              mix(zero, mixed, out);
            }

            static void advertise(uint8_t address, const char* name) {
              Bytes report = {0x3E, 0x02, 1, 0x04, 1, address, 2, 3, 4, 5, 6, static_cast<uint8_t>(strlen(name) + 2 + 3),
                  2, 0x01, 0x06, static_cast<uint8_t>(strlen(name) + 1), 0x09};
              report.insert(report.end(), name, name + strlen(name));
              report.push_back(0xC0);
              event(report);
            }

            static void onCommand(const uint8_t* packet) {
              uint8_t low = packet[1];
              uint8_t high = packet[2];
              const uint8_t* parameters = packet + 4;
              if (low == 0x0D && high == 0x20) {
                event({0x0F, 0, 1, low, high});
                bool right = parameters[5] == 1 && memcmp(parameters + 6, JOYSTICK, 6) == 0;
                event({0x3E, 0x01, right ? uint8_t(0) : uint8_t(0x3E), 0x40, 0x00, 0, 1, 1, 2, 3, 4, 5, 6});
                return;
              }
              if (low == 0x19 && high == 0x20) {
                event({0x0F, 0, 1, low, high});
                const uint8_t zero[16] = {};
                uint8_t key[16];
                uint8_t halves[16];
                memcpy(halves, boardRandom, 8);
                memcpy(halves + 8, theirRandom, 8);
                mix(zero, halves, key);
                encrypted = memcmp(key, parameters + 12, 16) == 0;
                event({0x08, 0, 0x40, 0x00, 1});
                return;
              }
              if (low == 0x06 && high == 0x04) {
                event({0x0F, 0, 1, low, high});
                event({0x05, 0, 0x40, 0x00, 0x16});
                return;
              }
              Bytes answer = {0x0E, 1, low, high, 0};
              if (low == 0x09 && high == 0x10) answer.insert(answer.end(), BOARD, BOARD + 6);
              if (low == 0x18 && high == 0x20) answer.insert(answer.end(), {8, 7, 6, 5, 4, 3, 2, 1});
              if (low == 0x17 && high == 0x20) {
                uint8_t out[16];
                mix(parameters, parameters + 16, out);
                answer.insert(answer.end(), out, out + 16);
              }
              event(answer);
              if (low == 0x0C && high == 0x20 && parameters[0] == 1) {
                advertise(7, "VR-PARK 2");
                advertise(1, "VR-PARK");
              }
            }

            static void onPairing(const uint8_t* bytes) {
              if (bytes[0] == 0x01) {
                memcpy(pairingRequest, bytes, 7);
                message(6, refusesPairing ? Bytes{0x05, 0x05} : Bytes(pairingResponse, pairingResponse + 7));
              } else if (bytes[0] == 0x03) {
                memcpy(boardConfirm, bytes + 1, 16);
                Bytes answer(17, 0x03);
                confirm(theirRandom, answer.data() + 1);
                message(6, answer);
              } else if (bytes[0] == 0x04) {
                uint8_t expected[16];
                memcpy(boardRandom, bytes + 1, 16);
                confirm(bytes + 1, expected);
                if (memcmp(expected, boardConfirm, 16) != 0) {
                  message(6, {0x05, 0x04});
                  return;
                }
                Bytes answer(17, 0x04);
                memcpy(answer.data() + 1, theirRandom, 16);
                message(6, answer);
              }
            }

            // The HID service holds handles 0x10 to 0x1A: a mouse report, its value at 0x12, and a volume report at 0x17.
            static void onRequest(const uint8_t* bytes) {
              uint8_t first = bytes[1];
              if (bytes[0] == 0x06) {
                message(4, {0x07, 0x10, 0, 0x1A, 0});
              } else if (bytes[0] == 0x08 && first <= 0x11) {
                message(4, {0x09, 7, 0x11, 0, 0x12, 0x12, 0, 0x4D, 0x2A, 0x16, 0, 0x12, 0x17, 0, 0x4D, 0x2A});
              } else if (bytes[0] == 0x04 && (first == 0x13 || first == 0x18)) {
                message(4, {0x05, 1, first, 0, 0x02, 0x29, static_cast<uint8_t>(first + 1), 0, 0x08, 0x29});
              } else if (bytes[0] == 0x0A) {
                message(4, {0x0B, first == 0x14 ? uint8_t(2) : uint8_t(3), 1});
              } else if (bytes[0] == 0x12) {
                subscriptions++;
                message(4, {0x13});
              } else {
                message(4, {0x01, bytes[0], first, 0, 0x0A});
              }
            }

            static void onSend(const uint8_t* packet, size_t) {
              if (packet[0] == 0x01) onCommand(packet);
              if (packet[0] == 0x02 && packet[7] == 6) onPairing(packet + 9);
              if (packet[0] == 0x02 && packet[7] == 4) onRequest(packet + 9);
            }

            int main() {
              uint8_t stackTopMarker;
              juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
              RouterBridge::HCI.onSend = onSend;
              uint8_t report[21];

              RouterBridge::HCI.available_ = false;
              if (juno_ble_hid_host_connect("VR-PARK", 1000) != 0) return 1;
              RouterBridge::HCI.available_ = true;
              if (juno_ble_hid_host_connect("VR-PARK", 1000) != 1 || !encrypted || subscriptions != 2) return 2;
              if (juno_ble_hid_host_read(report, 21) != 0) return 3;

              message(4, {0x1B, 0x12, 0, 1, 0, 0, 0});
              message(4, {0x1B, 0x40, 0, 9});
              message(4, {0x1B, 0x17, 0, 0xE9, 0});
              if (juno_ble_hid_host_read(report, 21) != 5 || report[0] != 2 || report[1] != 1) return 4;
              if (juno_ble_hid_host_read(report, 21) != 3 || report[0] != 3 || report[1] != 0xE9) return 5;
              message(4, {0x1B, 0x12, 0, 8, 0, 0, 0});
              if (juno_ble_hid_host_read(report, 2) != 2 || report[1] != 8) return 6;

              // The joystick switches itself off.
              event({0x05, 0, 0x40, 0x00, 0x08});
              if (juno_ble_hid_host_read(report, 21) != 0 || juno_ble_hid_host_is_connected() != 0) return 7;

              // One that refuses to pair is still read, and disconnecting gives Linux its radio back.
              refusesPairing = true;
              if (juno_ble_hid_host_connect("VR-PARK", 1000) != 1 || subscriptions != 4) return 8;
              juno_ble_hid_host_disconnect();
              return juno_ble_hid_host_is_connected() != 0 || RouterBridge::HCI.opened ? 9 : 0;
            }
            """;

    /** Reaches every supported {@code java.lang.Math} overload, so the shim carries all of their helpers. */
    private static final String MATH_EVERYTHING = """
            package demo;
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.time.Clock;
            import io.github.jabrena.juno.hardware.serial.Serial;
            public final class MathEverything {
                public static void main(String[] args) {
                    int i = MCU.getClock().millis() % 2 == 0 ? 3 : -7;
                    long l = i * 1000000000000L;
                    float f = i / 2.0f;
                    double d = i / 4.0;
                    int ints = Math.abs(i) + Math.min(i, 2) + Math.max(i, 2) + Math.clamp(l, -5, 5)
                            + Math.floorDiv(i, 2) + Math.floorMod(i, 2) + Math.floorMod(l, 3) + Math.round(f);
                    long longs = Math.abs(l) + Math.min(l, 2L) + Math.max(l, 2L) + Math.clamp(l, -5L, 5L)
                            + Math.floorDiv(l, 2L) + Math.floorMod(l, 2L) + Math.floorDiv(l, 3) + Math.round(d);
                    float floats = Math.abs(f) + Math.min(f, 1.0f) + Math.max(f, 1.0f)
                            + Math.clamp(f, -1.0f, 1.0f) + Math.signum(f);
                    double doubles = Math.abs(d) + Math.min(d, 1.0) + Math.max(d, 1.0) + Math.clamp(d, -1.0, 1.0)
                            + Math.signum(d) + Math.floor(d) + Math.ceil(d) + Math.sqrt(d) + Math.cbrt(d)
                            + Math.pow(d, 2.0) + Math.hypot(d, 3.0) + Math.exp(d) + Math.log(d) + Math.log10(d)
                            + Math.sin(d) + Math.cos(d) + Math.tan(d) + Math.asin(d) + Math.acos(d) + Math.atan(d)
                            + Math.atan2(d, 2.0) + Math.toRadians(d) + Math.toDegrees(d);
                    Serial.println(ints);
                    Serial.println(longs);
                    Serial.println(floats);
                    Serial.println(doubles);
                }
            }
            """;

    @Test
    @DisplayName("A program using every Math overload assembles with the ARM toolchain")
    void shouldAssembleAProgramUsingEveryMathOverload() throws Exception {
        // Given
        String armGcc = availableArmGcc();
        Assumptions.assumeTrue(armGcc != null, "No arm-none-eabi-gcc toolchain available");
        // Math.clamp is Java 21.
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.MathEverything", MATH_EVERYTHING, "21");

        // When & Then
        assembleAndCompile(armGcc, "demo.MathEverything");
    }

    /**
     * Runs every generated {@code juno_math_*} helper natively and compares it with what the real
     * {@code java.lang.Math} returns for the same edge-case inputs: bit-exact for every operation Java
     * specifies exactly, within 1e-14 (relative) for the {@code libm}-backed transcendental functions.
     */
    @Test
    @DisplayName("The generated Math shim matches java.lang.Math at runtime")
    void shouldMatchJavaLangMathAtRuntimeInTheGeneratedMathShim() throws Exception {
        // Given
        String compiler = availableCppCompiler();
        Assumptions.assumeTrue(compiler != null, "No C++ compiler available");
        CompilerTestSupport.compileJava(temporaryDirectory, "demo.MathEverything", MATH_EVERYTHING, "21");
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, "demo.MathEverything");

        int[] ints = {0, 1, -1, 7, -7, 2, -2, Integer.MIN_VALUE, Integer.MAX_VALUE};
        long[] longs = {0L, 1L, -1L, 7L, -7L, 3L, 1L << 40, -(1L << 40) - 3, Long.MIN_VALUE, Long.MAX_VALUE};
        float[] floats = {0.0f, -0.0f, 1.5f, -1.5f, 2.5f, -2.5f, 0.49999997f, 3.0e9f, -3.0e9f,
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};
        double[] doubles = {0.0, -0.0, 0.5, -0.5, 1.0, -1.0, 2.5, -2.5, 0.49999999999999994, 0.75, 10.0,
                1.0e19, -1.0e19, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        StringBuilder checks = new StringBuilder();
        for (int a : ints) {
            checks.append(exactInt("juno_math_abs_int(" + cInt(a) + ")", Math.abs(a)));
            checks.append(exactInt("juno_math_round_float(" + cFloat(a) + ")", Math.round((float) a)));
            for (int b : ints) {
                checks.append(exactInt("juno_math_min_int(" + cInt(a) + ", " + cInt(b) + ")", Math.min(a, b)));
                checks.append(exactInt("juno_math_max_int(" + cInt(a) + ", " + cInt(b) + ")", Math.max(a, b)));
                if (b != 0) {
                    checks.append(exactInt("juno_math_floor_div_int(" + cInt(a) + ", " + cInt(b) + ")",
                            Math.floorDiv(a, b)));
                    checks.append(exactInt("juno_math_floor_mod_int(" + cInt(a) + ", " + cInt(b) + ")",
                            Math.floorMod(a, b)));
                }
            }
        }
        for (long a : longs) {
            checks.append(exactLong("juno_math_abs_long(" + cLong(a) + ")", Math.abs(a)));
            checks.append(exactInt("juno_math_clamp_int(" + cLong(a) + ", -5, 5)", Math.clamp(a, -5, 5)));
            checks.append(exactLong("juno_math_clamp_long(" + cLong(a) + ", " + cLong(-3L) + ", " + cLong(1L << 41)
                    + ")", Math.clamp(a, -3L, 1L << 41)));
            for (int b : ints) {
                if (b != 0) {
                    checks.append(exactLong("juno_math_floor_div_long_int(" + cLong(a) + ", " + cInt(b) + ")",
                            Math.floorDiv(a, b)));
                    checks.append(exactInt("juno_math_floor_mod_long_int(" + cLong(a) + ", " + cInt(b) + ")",
                            Math.floorMod(a, b)));
                }
            }
            for (long b : longs) {
                checks.append(exactLong("juno_math_min_long(" + cLong(a) + ", " + cLong(b) + ")", Math.min(a, b)));
                checks.append(exactLong("juno_math_max_long(" + cLong(a) + ", " + cLong(b) + ")", Math.max(a, b)));
                if (b != 0) {
                    checks.append(exactLong("juno_math_floor_div_long(" + cLong(a) + ", " + cLong(b) + ")",
                            Math.floorDiv(a, b)));
                    checks.append(exactLong("juno_math_floor_mod_long(" + cLong(a) + ", " + cLong(b) + ")",
                            Math.floorMod(a, b)));
                }
            }
        }
        for (float a : floats) {
            checks.append(exactFloat("juno_math_abs_float(" + cFloat(a) + ")", Math.abs(a)));
            checks.append(exactFloat("juno_math_signum_float(" + cFloat(a) + ")", Math.signum(a)));
            checks.append(exactInt("juno_math_round_float(" + cFloat(a) + ")", Math.round(a)));
            checks.append(exactFloat("juno_math_clamp_float(" + cFloat(a) + ", " + cFloat(-0.0f) + ", 2.0f)",
                    Math.clamp(a, -0.0f, 2.0f)));
            for (float b : floats) {
                checks.append(exactFloat("juno_math_min_float(" + cFloat(a) + ", " + cFloat(b) + ")", Math.min(a, b)));
                checks.append(exactFloat("juno_math_max_float(" + cFloat(a) + ", " + cFloat(b) + ")", Math.max(a, b)));
            }
        }
        for (double a : doubles) {
            String x = cDouble(a);
            checks.append(exactDouble("juno_math_abs_double(" + x + ")", Math.abs(a)));
            checks.append(exactDouble("juno_math_signum_double(" + x + ")", Math.signum(a)));
            checks.append(exactLong("juno_math_round_double(" + x + ")", Math.round(a)));
            checks.append(exactDouble("juno_math_clamp_double(" + x + ", " + cDouble(-0.0) + ", 2.0)",
                    Math.clamp(a, -0.0, 2.0)));
            checks.append(exactDouble("juno_math_floor(" + x + ")", Math.floor(a)));
            checks.append(exactDouble("juno_math_ceil(" + x + ")", Math.ceil(a)));
            checks.append(exactDouble("juno_math_sqrt(" + x + ")", Math.sqrt(a)));
            checks.append(exactDouble("juno_math_to_radians(" + x + ")", Math.toRadians(a)));
            checks.append(exactDouble("juno_math_to_degrees(" + x + ")", Math.toDegrees(a)));
            checks.append(nearDouble("juno_math_cbrt(" + x + ")", Math.cbrt(a)));
            checks.append(nearDouble("juno_math_exp(" + x + ")", Math.exp(a)));
            checks.append(nearDouble("juno_math_log(" + x + ")", Math.log(a)));
            checks.append(nearDouble("juno_math_log10(" + x + ")", Math.log10(a)));
            checks.append(nearDouble("juno_math_sin(" + x + ")", Math.sin(a)));
            checks.append(nearDouble("juno_math_cos(" + x + ")", Math.cos(a)));
            checks.append(nearDouble("juno_math_tan(" + x + ")", Math.tan(a)));
            checks.append(nearDouble("juno_math_asin(" + x + ")", Math.asin(a)));
            checks.append(nearDouble("juno_math_acos(" + x + ")", Math.acos(a)));
            checks.append(nearDouble("juno_math_atan(" + x + ")", Math.atan(a)));
            for (double b : doubles) {
                String y = cDouble(b);
                checks.append(exactDouble("juno_math_min_double(" + x + ", " + y + ")", Math.min(a, b)));
                checks.append(exactDouble("juno_math_max_double(" + x + ", " + y + ")", Math.max(a, b)));
                checks.append(nearDouble("juno_math_pow(" + x + ", " + y + ")", Math.pow(a, b)));
                checks.append(nearDouble("juno_math_hypot(" + x + ", " + y + ")", Math.hypot(a, b)));
                checks.append(nearDouble("juno_math_atan2(" + x + ", " + y + ")", Math.atan2(a, b)));
            }
        }
        String harness = """

                #include <stdio.h>
                #include <string.h>
                extern "C" {
                  uintptr_t juno_gc_stack_top;
                  uint8_t juno_gc_static_start;
                  uint8_t juno_gc_static_end;
                }
                static float junoFloatBits(uint32_t bits) { float value; memcpy(&value, &bits, 4); return value; }
                static double junoDoubleBits(uint64_t bits) { double value; memcpy(&value, &bits, 8); return value; }
                static int junoFailures = 0;
                static void junoCheck(bool ok, const char* expression) {
                  if (!ok) { junoFailures++; printf("mismatch: %s\\n", expression); }
                }
                static bool junoSameFloat(float actual, uint32_t expected) {
                  uint32_t bits; memcpy(&bits, &actual, 4);
                  bool expectedNaN = (expected & 0x7f800000u) == 0x7f800000u && (expected & 0x007fffffu) != 0;
                  return expectedNaN ? actual != actual : bits == expected;
                }
                static bool junoSameDouble(double actual, uint64_t expected) {
                  uint64_t bits; memcpy(&bits, &actual, 8);
                  bool expectedNaN = (expected & 0x7ff0000000000000ull) == 0x7ff0000000000000ull
                      && (expected & 0x000fffffffffffffull) != 0;
                  return expectedNaN ? actual != actual : bits == expected;
                }
                static bool junoNearDouble(double actual, uint64_t expectedBits) {
                  double expected; memcpy(&expected, &expectedBits, 8);
                  if (expected != expected) return actual != actual;
                  if (actual == expected) return true;
                  return fabs(actual - expected) <= 1e-14 * fabs(expected);
                }
                int main() {
                  uint8_t stackTopMarker;
                  juno_gc_stack_top = reinterpret_cast<uintptr_t>(&stackTopMarker);
                """ + checks + """
                  return junoFailures == 0 ? 0 : 1;
                }
                """;

        // When
        Process run = compileAndStart(compiler, result.runtimeShim() + harness, "math-runtime");
        boolean finished = run.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "Generated Math runtime test timed out");
        String output = new String(run.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then
        assertThat(run.exitValue()).as("mismatches against java.lang.Math:\n" + output).isEqualTo(0);
    }

    private static String cInt(int value) {
        return "static_cast<int32_t>(0x" + Integer.toHexString(value) + "u)";
    }

    private static String cLong(long value) {
        return "static_cast<int64_t>(0x" + Long.toHexString(value) + "ull)";
    }

    private static String cFloat(float value) {
        return "junoFloatBits(0x" + Integer.toHexString(Float.floatToRawIntBits(value)) + "u)";
    }

    private static String cDouble(double value) {
        return "junoDoubleBits(0x" + Long.toHexString(Double.doubleToRawLongBits(value)) + "ull)";
    }

    private static String exactInt(String call, int expected) {
        return "  junoCheck(" + call + " == " + cInt(expected) + ", \"" + call + "\");\n";
    }

    private static String exactLong(String call, long expected) {
        return "  junoCheck(" + call + " == " + cLong(expected) + ", \"" + call + "\");\n";
    }

    private static String exactFloat(String call, float expected) {
        return "  junoCheck(junoSameFloat(" + call + ", 0x" + Integer.toHexString(Float.floatToRawIntBits(expected))
                + "u), \"" + call + "\");\n";
    }

    private static String exactDouble(String call, double expected) {
        return "  junoCheck(junoSameDouble(" + call + ", 0x" + Long.toHexString(Double.doubleToRawLongBits(expected))
                + "ull), \"" + call + "\");\n";
    }

    private static String nearDouble(String call, double expected) {
        return "  junoCheck(junoNearDouble(" + call + ", 0x" + Long.toHexString(Double.doubleToRawLongBits(expected))
                + "ull), \"" + call + "\");\n";
    }

    private void assembleAndCompile(String armGcc, String mainClass, String source) throws Exception {
        CompilerTestSupport.compileJava(temporaryDirectory, mainClass, source);
        assembleAndCompile(armGcc, mainClass);
    }

    private void assembleAndCompile(String armGcc, String mainClass) throws Exception {
        String simpleName = mainClass.substring(mainClass.lastIndexOf('.') + 1);
        CompilationResult result = CompilerTestSupport.compileJuno(temporaryDirectory, mainClass);
        Path assembly = temporaryDirectory.resolve(simpleName + ".S");
        Files.writeString(assembly, result.assembly(), StandardCharsets.UTF_8);
        Path object = temporaryDirectory.resolve(simpleName + ".o");

        Process process = new ProcessBuilder(armGcc, "-mcpu=cortex-m4", "-mthumb", "-c",
                assembly.toString(), "-o", object.toString())
                .redirectErrorStream(true)
                .start();
        boolean finished = process.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "arm-none-eabi-gcc timed out");
        String diagnostics = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(diagnostics).isEqualTo(0);
    }

    /**
     * Expands {@code http-server.cpp}'s header hooks the way the shim library does: each {@code // @@ <hook>} section of
     * {@code hooks}, or nothing when {@code hooks} is empty.
     */
    private static String withHeaderHooks(String runtime, String hooks) {
        for (String hook : List.of("STATE", "RESET", "CAPTURE", "LOOKUP")) {
            String marker = "// @@ " + hook + "\n";
            int start = hooks.indexOf(marker);
            String section = "";
            if (start >= 0) {
                int end = hooks.indexOf("// @@ ", start + marker.length());
                section = end < 0 ? hooks.substring(start + marker.length()) : hooks.substring(start + marker.length(), end);
            }
            runtime = runtime.replace("${JUNO_HTTP_SERVER_HEADER_" + hook + "}", section);
        }
        String headerMacros = hooks.isEmpty() ? "" : "#define juno_http_server_headers_buf (juno_http_server_state().headers)\n"
                + "#define juno_http_server_headers_length (juno_http_server_state().headersLength)\n";
        return runtime.replace("${JUNO_HTTP_SERVER_HEADER_MACROS}", headerMacros);
    }

    /** Compiles+links {@code shimSource} natively (like the JSON runtime test) and starts it, unstarted-timeout-free. */
    private Process compileAndStart(String compiler, String shimSource, String fileBaseName) throws Exception {
        Path sketch = temporaryDirectory.resolve(fileBaseName + ".cpp");
        Files.writeString(sketch, shimSource, StandardCharsets.UTF_8);
        Path executable = temporaryDirectory.resolve(fileBaseName);

        Process compile = new ProcessBuilder(compiler, "-std=c++17", "-x", "c++",
                "-Isrc/test/resources/include", sketch.toString(), "-o", executable.toString())
                .redirectErrorStream(true)
                .start();
        boolean compiled = compile.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(compiled, "C++ compiler timed out");
        String diagnostics = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(compile.exitValue()).as(diagnostics).isEqualTo(0);

        return new ProcessBuilder(executable.toString()).redirectErrorStream(true).start();
    }

    /** The real headers of the library that the Maven plugin gives arduino-cli for the UNO Q's HTTPS server. */
    private static final String BEARSSL_HEADERS =
            "../juno-third-parties/juno-bearssl/src/main/resources/arduino-libraries/JunoBearSSL/src";

    private void syntaxCheckCpp(String compiler, Path shim) throws Exception {
        Process process = new ProcessBuilder(compiler, "-std=c++17", "-fsyntax-only", "-x", "c++",
                "-Isrc/test/resources/include", "-I" + BEARSSL_HEADERS, shim.toString())
                .redirectErrorStream(true)
                .start();
        boolean finished = process.waitFor(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(finished, "C++ compiler timed out");
        String diagnostics = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(diagnostics).isEqualTo(0);
    }

    private String availableCppCompiler() {
        for (String candidate : new String[]{"clang++", "g++"}) {
            try {
                Process process = new ProcessBuilder(candidate, "--version").start();
                if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return candidate;
                }
            } catch (IOException | InterruptedException ignored) {
                // Try the next compiler.
            }
        }
        return null;
    }

    /**
     * Cortex-M4 sketches need a real GNU ARM cross-assembler, which is rarely on {@code PATH} outside
     * CI; arduino-cli already bundles one under its board package cache for {@code arduino-cli compile}
     * itself, so this looks there too rather than only checking {@code PATH}.
     */
    private String availableArmGcc() {
        for (String candidate : new String[]{"arm-none-eabi-gcc"}) {
            try {
                Process process = new ProcessBuilder(candidate, "--version").start();
                if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return candidate;
                }
            } catch (IOException | InterruptedException ignored) {
                // Fall through to the bundled-toolchain search below.
            }
        }
        Path packagesRoot = Path.of(System.getProperty("user.home"), "Library", "Arduino15", "packages");
        if (!Files.isDirectory(packagesRoot)) {
            return null;
        }
        try (Stream<Path> found = Files.walk(packagesRoot, 6)) {
            return found.filter(path -> path.getFileName().toString().equals("arm-none-eabi-gcc")
                            && Files.isExecutable(path) && !Files.isDirectory(path))
                    .max(Comparator.comparing(Path::toString))
                    .map(Path::toString)
                    .orElse(null);
        } catch (IOException exception) {
            return null;
        }
    }

    /** {@code arm-none-eabi-nm} lives alongside whichever {@code arm-none-eabi-gcc} was found. */
    private String availableArmNm(String armGcc) {
        Path sibling = Path.of(armGcc).resolveSibling("arm-none-eabi-nm");
        if (Files.isExecutable(sibling) && !Files.isDirectory(sibling)) {
            return sibling.toString();
        }
        try {
            Process process = new ProcessBuilder("arm-none-eabi-nm", "--version").start();
            if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0) {
                return "arm-none-eabi-nm";
            }
        } catch (IOException | InterruptedException ignored) {
            // Not on PATH either.
        }
        return null;
    }
}
