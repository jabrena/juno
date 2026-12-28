package io.github.jabrena.juno.benchmark;

import io.github.jabrena.juno.CompilationRequest;
import io.github.jabrena.juno.CompilationResult;
import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.JunoCompiler;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.hardware.MCU;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Compiles the benchmark through {@link JunoCompiler} for every board with a built-in LED, the in-process counterpart of
 * {@code juno:verify}: a board the benchmark no longer compiles for fails here without Docker or arduino-cli.
 */
class LoopAndGpioBenchmarkCompilationTest {

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = Board.class, names = "M5_CORE_P4X", mode = EnumSource.Mode.EXCLUDE)
    void compilesForEveryBoardWithABuiltInLed(Board board) throws URISyntaxException {
        CompilationResult result = compile(board);

        assertThat(result.assembly()).isNotBlank();
        assertThat(result.entryPointSymbol()).isNotBlank();
    }

    /** The benchmark toggles the built-in LED, which the CoreP4X does not have. */
    @Test
    void isRejectedForTheBoardWithoutABuiltInLed() {
        assertThatThrownBy(() -> compile(Board.M5_CORE_P4X)).isInstanceOf(CompileException.class)
                .hasMessageContaining("has no built-in LED");
    }

    private static CompilationResult compile(Board board) throws URISyntaxException {
        return new JunoCompiler().compile(new CompilationRequest(
                List.of(classesRoot(LoopAndGpioBenchmark.class), classesRoot(MCU.class)),
                LoopAndGpioBenchmark.class.getName(), false, Optional.of(board.id())));
    }

    private static Path classesRoot(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }
}
