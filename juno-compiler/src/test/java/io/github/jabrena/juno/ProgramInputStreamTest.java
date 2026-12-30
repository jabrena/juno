package io.github.jabrena.juno;

import io.github.jabrena.juno.linker.LinkedMethod;
import io.github.jabrena.juno.linker.Program;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A program's own {@code InputStream} classes: every call used to take their objects for runtime handles. */
@DisplayName("InputStream classes of the program's own")
class ProgramInputStreamTest {
    private static final String BRIDGE = "io/github/jabrena/juno/hardware/internal/ProgramInputStreams";
    private static final String OBJECT_CHECK = "juno_input_stream_is_object";
    private static final String STREAM_CLASS = """
            package demo;
            import java.io.IOException;
            import java.io.InputStream;
            class Zeros extends InputStream {
                private int left = 3;
                @Override public int read() { return left-- > 0 ? 0 : -1; }
                @Override public void close() throws IOException { super.close(); left = 0; }
            }
            """;

    @TempDir
    Path directory;

    @Test
    @DisplayName("Calls reach the program's methods, and the inherited bodies where it has none")
    void shouldReachTheProgramsMethods() throws Exception {
        // Given
        CompilerTestSupport.compileJava(directory, "demo.Zeros", STREAM_CLASS);
        compileMain("InputStream in = new Zeros(); in.read(); in.read(new byte[4], 0, 4); in.available(); in.close();");

        // When
        Program program = CompilerTestSupport.link(directory, "demo.Main");
        String shim = CompilerTestSupport.compileJuno(directory, "demo.Main").runtimeShim();

        // Then
        assertThat(names(program)).contains(BRIDGE + ".read()", "demo/Zeros.read()", "demo/Zeros.close()",
                BRIDGE + ".close()", BRIDGE + ".available()",
                "io/github/jabrena/juno/hardware/internal/ProgramInputStream.read()",
                "io/github/jabrena/juno/hardware/internal/ProgramInputStream.close()");
        assertThat(shim).contains(OBJECT_CHECK, "juno_input_stream_read(int32_t handle)");
        // It opens no file, so the SD runtime stays out.
        assertThat(shim).doesNotContain("juno_sd_open");
    }

    @Test
    @DisplayName("A subclass of the program's own stream class counts too, created through a constructor reference")
    void shouldAcceptASubclassOfAProgramStream() throws Exception {
        // Given
        CompilerTestSupport.compileJava(directory, "demo.Zeros", STREAM_CLASS);
        CompilerTestSupport.compileJava(directory, "demo.More", """
                package demo;
                final class More extends Zeros {
                    @Override public int read() { return super.read() + 1; }
                    interface Source { java.io.InputStream open(); }
                }
                """);
        compileMain("More.Source source = More::new; source.open().read();");

        // When & Then
        assertThat(names(CompilerTestSupport.link(directory, "demo.Main")))
                .contains(BRIDGE + ".read()", "demo/More.read()", "demo/Zeros.read()");
    }

    @Test
    @DisplayName("Properties.load refuses the program's own stream with an exception instead of a hang")
    void shouldRouteProperties() throws Exception {
        // Given
        CompilerTestSupport.compileJava(directory, "demo.Zeros", STREAM_CLASS);
        compileMain("new java.util.Properties().load(new Zeros());");

        // When & Then
        assertThat(names(CompilerTestSupport.link(directory, "demo.Main"))).contains(BRIDGE + ".load()");
    }

    @Test
    @DisplayName("A program that creates no such stream compiles to the same output, even with the class on its path")
    void shouldLeaveOtherProgramsAlone() throws Exception {
        // Given
        Files.writeString(directory.resolve("a.txt"), "a");
        compileMain("InputStream in = Main.class.getResourceAsStream(\"/a.txt\"); in.read(); in.close();");
        CompilationResult before = CompilerTestSupport.compileJuno(directory, "demo.Main");

        // When
        CompilerTestSupport.compileJava(directory, "demo.Zeros", STREAM_CLASS);
        CompilationResult after = CompilerTestSupport.compileJuno(directory, "demo.Main");

        // Then
        assertThat(after.runtimeShim()).isEqualTo(before.runtimeShim()).doesNotContain(OBJECT_CHECK);
        assertThat(after.assembly()).isEqualTo(before.assembly());
        assertThat(names(CompilerTestSupport.link(directory, "demo.Main"))).noneMatch(name -> name.startsWith(BRIDGE));
    }

    private void compileMain(String body) throws Exception {
        CompilerTestSupport.compileJava(directory, "demo.Main", """
                package demo;
                import java.io.InputStream;
                public final class Main {
                    public static void main(String[] args) throws Exception {
                        BODY
                    }
                }
                """.replace("BODY", body));
    }

    private List<String> names(Program program) {
        return program.methods().stream().map(LinkedMethod::method)
                .map(method -> method.reference().owner() + "." + method.name() + "()").toList();
    }
}
