package io.github.jabrena.juno.benchmark;

import io.github.jabrena.juno.CompilationRequest;
import io.github.jabrena.juno.CompilationResult;
import io.github.jabrena.juno.JunoCompiler;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.hardware.MCU;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compiles the benchmark through {@link JunoCompiler} for every board, the in-process counterpart of
 * {@code juno:verify}: a board the benchmark no longer compiles for fails here without Docker or arduino-cli.
 */
class LoopAndGpioBenchmarkCompilationTest {

    @ParameterizedTest(name = "{0}")
    @EnumSource(Board.class)
    void compilesForEveryBoard(Board board) throws URISyntaxException {
        CompilationResult result = compile(board);

        assertThat(result.assembly()).isNotBlank();
        assertThat(result.entryPointSymbol()).isNotBlank();
    }

    private static CompilationResult compile(Board board) throws URISyntaxException {
        Class<?> main = board == Board.M5_CORE_P4X ? CoreP4xLoopAndGpioBenchmark.class : LoopAndGpioBenchmark.class;
        return new JunoCompiler().compile(new CompilationRequest(
                List.of(classesRoot(LoopAndGpioBenchmark.class), classesRoot(MCU.class)),
                main.getName(), false, Optional.of(board.id())));
    }

    private static Path classesRoot(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }
}
