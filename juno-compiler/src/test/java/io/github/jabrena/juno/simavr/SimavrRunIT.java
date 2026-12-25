package io.github.jabrena.juno.simavr;

import io.github.jabrena.juno.CompilationResult;
import io.github.jabrena.juno.CompilerTestSupport;
import io.github.jabrena.juno.JunoCompiler;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.conformance.ConformanceWorkspace;
import io.github.jabrena.juno.conformance.EmulatedSketch;
import io.github.jabrena.juno.conformance.ProgramDirectory;
import io.github.jabrena.juno.conformance.ProgramSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The UNO R3 counterpart of {@code QemuRunIT}: every program that declares the board is built by {@code arduino-cli}
 * with the real {@code arduino:avr} core, run on simavr, which simulates the ATmega328P cycle by cycle at 16 MHz, and
 * its serial output compared with what the same source prints on OpenJDK. A program declares the board when it uses only
 * what the board supports and fits its 32 KB of flash and 2 KB of SRAM, stack included: nothing stops the main stack from
 * growing into the program's data, so one that links but is short of SRAM hangs or crashes here.
 *
 * <p>Opt-in: {@code ./mvnw -pl juno-compiler -am -Psimavr verify}. Skipped when Docker is not available. The image is
 * built from {@code src/test/docker/simavr/Dockerfile}; {@code -Djuno.simavrImage=<image>} uses a prebuilt one.
 */
@Tag("simavr")
@Testcontainers(disabledWithoutDocker = true)
class SimavrRunIT {
    private static final Board BOARD = Board.UNO_R3;
    private static final Path BASEDIR = Path.of(System.getProperty("basedir", ".")).toAbsolutePath().normalize();
    private static final Path HARNESS = BASEDIR.resolve("src/test/docker/simavr");
    private static final ConformanceWorkspace WORKSPACE = new ConformanceWorkspace(BASEDIR, "simavr",
            CompilerTestSupport.JUNO_API_CLASSES);
    private static final ProgramDirectory PROGRAMS =
            new ProgramDirectory(BASEDIR.resolve("src/test/qemu/programs"));
    private static final String PUBLISHED_IMAGE = System.getProperty("juno.simavrImage", "").trim();

    @Container
    private static final GenericContainer<?> SIMAVR_RUNNER = createRunner();

    private static GenericContainer<?> createRunner() {
        if (!PUBLISHED_IMAGE.isEmpty()) {
            return new GenericContainer<>(DockerImageName.parse(PUBLISHED_IMAGE));
        }
        return new GenericContainer<>(new ImageFromDockerfile("juno-simavr:bookworm-v1", false)
                .withFileFromPath(".", HARNESS));
    }

    @BeforeAll
    static void compilePrograms() throws IOException {
        List<Path> sources = new ArrayList<>(PROGRAMS.sources());
        sources.addAll(WORKSPACE.conformancePrograms().allSources());
        WORKSPACE.compilePrograms(sources);
        WORKSPACE.compileBaseline();
    }

    static Stream<Arguments> programs() {
        return PROGRAMS.programs().stream().filter(program -> program.declares(BOARD))
                .map(program -> Arguments.of(program.mainClass(), BOARD));
    }

    static Stream<Arguments> conformancePrograms() {
        return WORKSPACE.catalog().programs().stream().flatMap(program -> {
            ProgramSource source = WORKSPACE.source(program);
            return source.declares(BOARD) ? Stream.of(Arguments.of(source.mainClass(), BOARD, program.id()))
                    : Stream.empty();
        });
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("programs")
    void matchesTheJvmUnderSimavr(String mainClass, Board board) throws Exception {
        assertMatchesTheJvm(mainClass, board, "%s on %s under simavr".formatted(mainClass, board.displayName()));
    }

    @ParameterizedTest(name = "conformance {0} ({1}) [{2}]")
    @MethodSource("conformancePrograms")
    void primitiveConformanceMatchesTheJvmUnderSimavr(String mainClass, Board board, String programId)
            throws Exception {
        assertMatchesTheJvm(mainClass, board,
                "conformance %s (%s) on %s under simavr".formatted(programId, mainClass, board.displayName()));
    }

    private static void assertMatchesTheJvm(String mainClass, Board board, String description) throws Exception {
        String expected = WORKSPACE.baseline(mainClass);
        String actual = runUnderSimavr(mainClass, board);
        WORKSPACE.assertTranscript(board, mainClass, expected, actual, description);
    }

    private static String runUnderSimavr(String mainClass, Board board) throws Exception {
        String simpleName = mainClass.substring(mainClass.lastIndexOf('.') + 1);
        // arduino-cli requires the sketch directory and its .ino to share the program's name.
        Path sketch = WORKSPACE.generated(board, mainClass).resolve(simpleName);
        Files.createDirectories(sketch);
        CompilationResult result = new JunoCompiler().compileTo(WORKSPACE.junoClasspath(), mainClass,
                sketch.resolve("program.S"), sketch.resolve("shim.cpp"), false, Optional.of(board.id()));
        Files.writeString(sketch.resolve(simpleName + ".ino"),
                new EmulatedSketch(result.entryPointSymbol()).source());
        String work = "/work/" + simpleName;
        SIMAVR_RUNNER.copyFileToContainer(MountableFile.forHostPath(sketch), work);
        String command = "/harness/run.sh " + work;
        ExecResult run = SIMAVR_RUNNER.execInContainer("/harness/run.sh", work);
        WORKSPACE.writeEmulatorLog(board, mainClass, command, run.getStdout(), run.getStderr());
        assertThat(run.getExitCode()).as("build and run %s on %s:%n%s%s", mainClass, board.displayName(),
                run.getStdout(), run.getStderr()).isZero();
        return EmulatedSketch.transcript(run.getStdout(), command);
    }
}
