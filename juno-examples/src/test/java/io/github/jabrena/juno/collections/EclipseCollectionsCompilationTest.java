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

/** Compiler coverage for the Eclipse Collections primitive example. */
class EclipseCollectionsCompilationTest {
    @Test
    void compilesPrimitiveCollectionsWithoutBoxing() throws Exception {
        // Given
        CompilationResult result = compileExample();

        // Then
        assertThat(result.assembly()).contains("Entry point: " + EclipseCollectionsPrimitiveLists.class.getName());
        assertThat(result.runtimeShim()).contains("juno_system_arraycopy_words");
        assertThat(result.assembly()).doesNotContain("java/lang/Integer", "java/lang/Long");
    }

    @Test
    void compilesAllOtherPrimitiveListTypesWithoutBoxing() throws Exception {
        CompilationResult result = compileExample(EclipseCollectionsPrimitiveListsAllTypes.class);

        assertThat(result.assembly()).contains("Entry point: " + EclipseCollectionsPrimitiveListsAllTypes.class.getName());
        assertThat(result.assembly()).doesNotContain(
                "java/lang/Boolean", "java/lang/Byte", "java/lang/Character", "java/lang/Short",
                "java/lang/Float", "java/lang/Double");
    }

    private static CompilationResult compileExample() throws URISyntaxException {
        return compileExample(EclipseCollectionsPrimitiveLists.class);
    }

    private static CompilationResult compileExample(Class<?> mainClass) throws URISyntaxException {
        Path examples = Path.of("target/classes");
        Path api = Path.of(Watchdog.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path collectionsApi = Path.of(IntIterable.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path collections = Path.of(IntInterval.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return new JunoCompiler().compile(new CompilationRequest(List.of(examples, api, collectionsApi, collections),
                mainClass.getName(), false, Optional.of(Board.NANO_ESP32.id())));
    }
}
