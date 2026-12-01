package io.github.jabrena.juno.ir;

import io.github.jabrena.juno.CompilerTestSupport;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.lowering.BytecodeToIr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Static initializer order")
class StaticInitializerOrderTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    @DisplayName("Runs each initializer after the initializers of the classes it reads, as a JVM's first use does")
    void shouldRunDependenciesFirst() throws Exception {
        // Given: Main reads First through a helper method, and First reads Second; mutable statics, so every read is
        // a getstatic rather than a constant table
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.serial.Serial;
                public final class Main {
                    static int total = First.value() + 1;

                    public static void main(String[] args) {
                        Serial.println(total);
                    }
                }

                final class First {
                    static int value = Second.base * 2;

                    static int value() {
                        return value;
                    }
                }

                final class Second {
                    static int base = 20;
                }
                """;

        // When
        List<String> order = owners(order("demo.Main", source));

        // Then
        assertThat(order).containsSubsequence("demo/Second", "demo/First", "demo/Main");
    }

    @Test
    @DisplayName("Runs a class's initializer after the board API state it reads, such as MCU.getGpio()")
    void shouldRunBoardStateBeforeTheProgram() throws Exception {
        // Given: the SdFileOperations shape, a static field built from MCU.getGpio() in the main class
        String source = """
                package demo;
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.gpio.Gpio;
                public final class Main {
                    private static final Gpio GPIO = MCU.getGpio();

                    public static void main(String[] args) {
                        GPIO.pinMode(13, 1);
                    }
                }
                """;

        // When
        List<String> order = owners(order("demo.Main", source));

        // Then
        assertThat(order).containsSubsequence("io/github/jabrena/juno/hardware/internal/NativeGpio", "demo/Main");
    }

    private List<MethodRef> order(String mainClass, String source) throws Exception {
        CompilerTestSupport.compileJava(temporaryDirectory, mainClass, source);
        return new BytecodeToIr().lower(CompilerTestSupport.link(temporaryDirectory, mainClass))
                .staticInitializerOrder();
    }

    private List<String> owners(List<MethodRef> initializers) {
        return initializers.stream().map(MethodRef::owner).toList();
    }
}
