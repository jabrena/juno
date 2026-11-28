package io.github.jabrena.juno.collections;

import io.github.jabrena.juno.CompilationRequest;
import io.github.jabrena.juno.CompilationResult;
import io.github.jabrena.juno.JunoCompiler;
import io.github.jabrena.juno.annotations.Watchdog;
import io.github.jabrena.juno.board.Board;
import org.eclipse.collections.api.IntIterable;
import org.eclipse.collections.impl.list.primitive.IntInterval;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Compiler coverage for the Phase 1 Eclipse Collections primitive example. */
class EclipseCollectionsCompilationTest {
    @Test
    void compilesPrimitiveListAndIntervalOperationsWithoutBoxing() throws Exception {
        // Given
        CompilationResult result = compileExample();

        // Then
        assertThat(result.assembly()).contains("Entry point: " + EclipseCollectionsPrimitiveLists.class.getName());
        assertThat(result.runtimeShim()).contains("juno_system_arraycopy_words");
        assertThat(result.assembly()).doesNotContain("java/lang/Integer", "java/lang/Long");
    }

    private static CompilationResult compileExample() throws URISyntaxException {
        Path examples = Path.of("target/classes");
        Path api = Path.of(Watchdog.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path collectionsApi = Path.of(IntIterable.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path collections = Path.of(IntInterval.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return new JunoCompiler().compile(new CompilationRequest(List.of(examples, api, collectionsApi, collections),
                EclipseCollectionsPrimitiveLists.class.getName(), false, Optional.of(Board.NANO_ESP32.id())));
    }
}
