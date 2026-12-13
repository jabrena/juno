package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompilationRequest;
import io.github.jabrena.juno.CompilationResult;
import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.CompilerTestSupport;
import io.github.jabrena.juno.JunoCompiler;
import io.github.jabrena.juno.RuntimeConfig;
import io.github.jabrena.juno.board.Board;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The LLVM backend, through a fake {@code clang} that copies its LLVM IR input to its output, so the "assembly" these
 * tests read is the module the backend wrote; a real toolchain runs only when {@code JUNO_LLVM_HOME} names one.
 */
@DisplayName("LLVM backend")
class LlvmBackendTest {
    private static final String NANO_ESP32 = Board.NANO_ESP32.id();
    private static final String UNO_R3 = Board.UNO_R3.id();
    private static final String UNO_R4 = Board.UNO_R4_WIFI.id();
    private static final String AVR_PROGRAM = """
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class AvrProgram {
                public static void main(String[] args) {
                    Serial.begin(9600);
                    Serial.println(1);
                }
            }
            """;

    private static final String INT_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class IntProgram {
                private static int total;

                static int place(int all, int columns, int left, int right) {
                    if (columns == all) {
                        return 1;
                    }
                    int count = 0;
                    int free = all & ~(columns | left | right);
                    while (free != 0) {
                        int queen = free & -free;
                        free -= queen;
                        count += place(all, columns | queen, (left | queen) << 1, (right | queen) >>> 1);
                    }
                    return count;
                }

                public static void main(String[] args) throws InterruptedException {
                    Serial.begin(115200);
                    int[] values = new int[16];
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    for (int index = 0; index < values.length; index++) {
                        values[index] = read / (index - 20) + read % (index + 1) + (read >> index);
                    }
                    byte[] bytes = new byte[read];
                    bytes[0] = (byte) read;
                    char narrow = (char) (read + bytes[0]);
                    switch (read) {
                        case 1 -> total = 10;
                        case 2 -> total = 20;
                        default -> total = place((1 << 8) - 1, 0, 0, 0);
                    }
                    Thread.sleep(1_000);
                    Serial.print("total ");
                    Serial.println(total + values[read & 15] + narrow + bytes.length);
                }
            }
            """;

    private static final String SCALAR_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class ScalarProgram {
                private static double scale = 0.5;
                private double offset;

                static long mix(long seed, int round) {
                    long value = seed * 6364136223846793005L + round;
                    value ^= value >>> 33;
                    return value / (round - 7) + value % (round + 1) + (value << round);
                }

                static float ratio(float left, float right) {
                    return left > right ? left / right : left % right - -right;
                }

                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    long[] longs = new long[4];
                    double[] doubles = new double[4];
                    ScalarProgram program = new ScalarProgram();
                    program.offset = read * scale;
                    for (int index = 0; index < longs.length; index++) {
                        longs[index] = mix(read, index);
                        doubles[index] = (double) longs[index] / (index + 1.25) + program.offset;
                    }
                    float single = ratio(read * 0.25f, (float) doubles[1]);
                    Serial.println((int) single);
                    Serial.println((long) single);
                    Serial.println((int) doubles[2]);
                    Serial.println((long) doubles[3]);
                    Serial.println(longs[0] < longs[1] ? 1 : 0);
                    Serial.println(doubles[0] < doubles[1] ? 1 : 0);
                    Serial.println((float) doubles[0] + (double) single);
                    Serial.println(-doubles[0] * Math.sqrt(doubles[1]));
                }
            }
            """;

    private static final String SHAPE_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class ShapeProgram {
                static class Shape {
                    int sides;
                }

                static final class Square extends Shape {
                    Square() {
                        sides = 4;
                    }
                }

                static final class Triangle extends Shape {
                    Triangle() {
                        sides = 3;
                    }
                }

                static int describe(Shape value) {
                    if (value instanceof Square square) {
                        return 400 + square.sides;
                    }
                    if (value instanceof Triangle triangle) {
                        return 300 + triangle.sides;
                    }
                    return value == null ? -1 : 0;
                }

                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    Shape shape = read > 100 ? new Square() : new Triangle();
                    Serial.println(describe(shape));
                    Serial.println(describe(read > 5000 ? shape : null));
                }
            }
            """;

    private static final String GRID_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class GridProgram {
                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    int[][] grid = new int[3][4];
                    long[][][] cube = new long[2][2][3];
                    grid[read % 3][read % 4] = read;
                    cube[1][read % 2][2] = read * 3L;
                    Serial.println(grid[read % 3].length + grid[2][3] + (int) cube[1][1][2]);
                }
            }
            """;

    private static final String DISPATCH_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class DispatchProgram {
                interface Animal {
                    int legs();

                    long weight(int scale);
                }

                static final class Dog implements Animal {
                    public int legs() {
                        return 4;
                    }

                    public long weight(int scale) {
                        return 30L * scale;
                    }
                }

                static final class Bird implements Animal {
                    public int legs() {
                        return 2;
                    }

                    public long weight(int scale) {
                        return scale;
                    }
                }

                abstract static class Vehicle {
                    abstract int wheels();
                }

                static final class Car extends Vehicle {
                    int wheels() {
                        return 4;
                    }
                }

                static final class Bike extends Vehicle {
                    int wheels() {
                        return 2;
                    }
                }

                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    Animal animal = read > 100 ? new Dog() : new Bird();
                    Vehicle vehicle = read > 200 ? new Car() : new Bike();
                    Serial.println(animal.legs() + vehicle.wheels());
                    Serial.println(animal.weight(read));
                }
            }
            """;

    private static final String LAMBDA_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class LambdaProgram {
                interface Operation {
                    int apply(int value);
                }

                interface Factory {
                    Box create(int value);
                }

                static final class Box {
                    final int value;

                    Box(int value) {
                        this.value = value;
                    }

                    int doubled(int extra) {
                        return value * 2 + extra;
                    }
                }

                static int run(Operation operation, int value) {
                    return operation.apply(value);
                }

                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    Operation square = value -> value * value;
                    Operation shifted = value -> value + read;
                    Factory factory = Box::new;
                    Box box = factory.create(read);
                    Operation bound = box::doubled;
                    Runnable report = () -> Serial.println(run(square, 3) + run(shifted, 4) + run(bound, 5));
                    report.run();
                }
            }
            """;

    private static final String THREAD_PROGRAM = """
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class ThreadProgram {
                static final class Counter {
                    volatile boolean done;
                    long total;
                    int hits;
                }

                public static void main(String[] args) throws InterruptedException {
                    Counter counter = new Counter();
                    Thread worker = Thread.startVirtualThread(() -> {
                        for (int index = 0; index < 1000; index++) {
                            synchronized (counter) {
                                counter.hits++;
                                counter.total += index;
                            }
                        }
                        counter.done = true;
                    });
                    worker.join();
                    Serial.println(counter.done ? counter.hits : -1);
                    Serial.println(counter.total);
                }
            }
            """;

    private static final String EXCEPTION_PROGRAM = """
            import io.github.jabrena.juno.hardware.MCU;
            import io.github.jabrena.juno.hardware.serial.Serial;

            public class ExceptionProgram {
                static int deep(int depth, int value) {
                    if (depth == 0) {
                        if (value % 3 == 0) {
                            throw new IllegalStateException("deep");
                        }
                        return value;
                    }
                    return deep(depth - 1, value) + 1;
                }

                public static void main(String[] args) {
                    Serial.begin(115200);
                    int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0"));
                    try {
                        Serial.println(deep(3, read));
                    } catch (IllegalStateException e) {
                        Serial.println(e.getMessage());
                    } finally {
                        Serial.println("finally");
                    }
                    try {
                        Serial.println((1L << 40) / (read - read));
                    } catch (ArithmeticException e) {
                        Serial.println("division");
                    }
                }
            }
            """;

    @TempDir
    Path temporaryDirectory;

    @Test
    @DisplayName("Writes Java int semantics as LLVM IR: wrapping arithmetic, masked shifts and guarded division")
    void shouldWriteJavaIntSemantics() throws Exception {
        String module = compile("IntProgram", INT_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("; Generated by Juno's LLVM backend")
                .doesNotContain(" nsw ", " nuw ")
                .contains(", 31\n")
                .contains("icmp eq i32", ", -1\n", "select i1")
                .contains("sdiv i32", "srem i32", "ashr i32", "lshr i32")
                .contains("call void () @juno_panic()\n  unreachable");
    }

    @Test
    @DisplayName("Keeps every value in its own alloca slot for mem2reg, and calls the shim through full function types")
    void shouldUseSlotsAndTypedShimCalls() throws Exception {
        String module = compile("IntProgram", INT_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("%locals = alloca [", " = alloca i32, align 4", " = alloca i64, align 4")
                .contains("declare void @juno_serial_begin(i32)")
                .contains("call i32 (i32, i32) @juno_alloc", "call void (i32, i32) @juno_thread_sleep")
                .contains("define internal i32 @juno_fn")
                .contains("switch i32 ");
    }

    @Test
    @DisplayName("Records the stack top and zeroes the stack in an entry wrapper that calls main")
    void shouldWrapTheEntryPoint() throws Exception {
        String module = compile("IntProgram", INT_PROGRAM, copyingClang()).assembly();

        assertThat(module)
                .contains("define void @juno_IntProgram_asm(i32 %argument) nounwind \"no-jump-tables\"=\"true\" {")
                .contains("call ptr @llvm.stacksave.p0()", "store volatile i32 %top, ptr @juno_gc_stack_top")
                .contains("store volatile i32 0, ptr %word")
                .contains("call void (i32) @juno_IntProgram_main(i32 %argument)")
                .contains("define internal void @juno_IntProgram_main(i32 %argument0) nounwind "
                        + "\"no-jump-tables\"=\"true\" noinline {");
    }

    @Test
    @DisplayName("Appends the program layout's data sections and a shim that spills register windows before a GC scan")
    void shouldAppendDataAndSpillRegisterWindows() throws Exception {
        CompilationResult result = compile("IntProgram", INT_PROGRAM, copyingClang());

        assertThat(result.assembly()).contains("juno_gc_static_start:", "juno_gc_stack_top:", ".asciz \"total \"");
        assertThat(result.runtimeShim()).contains("extern \"C\" void xthal_window_spill(void);")
                .contains("xthal_window_spill();\n  juno_gc_scan_range(&stackMarker");
    }

    @Test
    @DisplayName("Leaves the assembly backends' shim without a register-window spill")
    void shouldNotSpillRegisterWindowsForTheAssemblyBackend() throws Exception {
        Path classes = CompilerTestSupport.compileJava(temporaryDirectory, "IntProgram", INT_PROGRAM);
        CompilationResult result = new JunoCompiler().compile(new CompilationRequest(
                CompilerTestSupport.classpath(classes), "IntProgram", false, Optional.of(NANO_ESP32),
                RuntimeConfig.DEFAULT));

        assertThat(result.runtimeShim()).doesNotContain("xthal_window_spill");
    }

    @Test
    @DisplayName("Returns 0 from a non-void method that leaves early with a pending exception")
    void shouldReturnZeroOnAPendingException() throws Exception {
        String source = """
                import io.github.jabrena.juno.hardware.MCU;
                import io.github.jabrena.juno.hardware.serial.Serial;

                public class ThrowingProgram {
                    static int doubled(int value) {
                        if (value < 0) {
                            throw new IllegalArgumentException("negative");
                        }
                        return value * 2;
                    }

                    public static void main(String[] args) {
                        int read = MCU.getGpio().analogRead(MCU.getGpio().analogPin("A0")) - 512;
                        try {
                            Serial.println(doubled(read));
                        } catch (IllegalArgumentException e) {
                            Serial.println(-1);
                        }
                    }
                }
                """;

        String module = compile("ThrowingProgram", source, copyingClang()).assembly();

        assertThat(module).contains("define internal i32 @juno_fn", "  ret i32 0\n");
    }

    @Test
    @DisplayName("Writes Java long semantics as native i64: wrapping, masked shifts, guarded division, three-way compare")
    void shouldWriteJavaLongSemantics() throws Exception {
        String module = compile("ScalarProgram", SCALAR_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("mul i64", "xor i64", "lshr i64", "shl i64")
                .contains(" = and i64 ", ", 63\n")
                .contains("icmp eq i64", "sdiv i64", "srem i64", ", i64 1, i64 ")
                .contains("icmp sgt i64", "icmp slt i64")
                .contains("define internal i64 @juno_fn", "  ret i64 ", "call i64 (i64, i32) @juno_fn");
    }

    @Test
    @DisplayName("Writes Java float and double semantics: IEEE operations, fcmpl/fcmpg NaN results, saturating conversions")
    void shouldWriteJavaFloatingPointSemantics() throws Exception {
        String module = compile("ScalarProgram", SCALAR_PROGRAM, copyingClang()).assembly();

        assertThat(module).doesNotContain(" fast ", " contract ", " nnan ")
                .contains("bitcast i32 ", " to float", "fdiv float", "frem float")
                .contains("fcmp ogt float", "fcmp uno float", "fcmp olt double")
                .contains("fmul double", "fadd double", "fdiv double", "fneg double")
                .contains("sitofp i32 ", "sitofp i64 ", "fpext float ", "fptrunc double ")
                .contains("call i32 (float) @llvm.fptosi.sat.i32.f32", "call i64 (float) @llvm.fptosi.sat.i64.f32")
                .contains("call i32 (double) @llvm.fptosi.sat.i32.f64", "call i64 (double) @llvm.fptosi.sat.i64.f64")
                .contains("declare i32 @llvm.fptosi.sat.i32.f32(float)");
    }

    @Test
    @DisplayName("Keeps long and double fields, statics, arrays and locals as word-aligned i64 values")
    void shouldStoreWideValuesAsI64() throws Exception {
        String module = compile("ScalarProgram", SCALAR_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("getelementptr i64, ptr ", "load i64, ptr ", "store i64 ")
                .contains("load i64, ptr @juno_static_")
                .doesNotContain("align 8");
    }

    @Test
    @DisplayName("Tests instanceof against the type id word, answering false for null without reading it")
    void shouldLowerInstanceOf() throws Exception {
        String module = compile("ShapeProgram", SHAPE_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("icmp eq i32 ", ", 0\n  br i1 ")
                .contains("label %instanceofDone", "phi i1 [ false, %instanceofEntry")
                .contains("zext i1 ");
    }

    @Test
    @DisplayName("Allocates multi-dimensional arrays depth-first, storing each nested array into its parent at once")
    void shouldLowerMultiDimensionalArrays() throws Exception {
        String module = compile("GridProgram", GRID_PROGRAM, copyingClang()).assembly();

        // int[3][4]: a 3-reference outer array and 4-int rows; long[2][2][3]: 2-reference arrays and 3-long leaves
        assertThat(module).contains("@juno_alloc(i32 16, i32 4)", "@juno_alloc(i32 20, i32 4)")
                .contains("@juno_alloc(i32 12, i32 4)", "@juno_alloc(i32 28, i32 4)");
    }

    @Test
    @DisplayName("Dispatches interface and virtual calls with a switch on the receiver's type id, panicking on no match")
    void shouldLowerInterfaceCalls() throws Exception {
        String module = compile("DispatchProgram", DISPATCH_PROGRAM, copyingClang()).assembly();

        assertThat(module).containsPattern("switch i32 %t\\d+, label %interfaceNoTarget\\.\\d+ \\[ i32 \\d+, label "
                        + "%interfaceTarget\\.\\d+ i32 \\d+, label %interfaceTarget\\.\\d+ ]")
                .contains("br label %interfaceDone")
                .containsPattern("interfaceNoTarget\\.\\d+:\n  call void \\(\\) @juno_panic\\(\\)\n  unreachable")
                .contains("call i64 (i32, i32) @juno_fn");
    }

    @Test
    @DisplayName("Lowers lambdas: a function word for a non-capturing one, an arena object with captures, direct calls")
    void shouldLowerLambdas() throws Exception {
        String module = compile("LambdaProgram", LAMBDA_PROGRAM, copyingClang()).assembly();

        // Non-capturing lambdas are the address of their read-only type id word, never an allocation
        assertThat(module).contains("ptrtoint ptr @juno_lambda_0 to i32")
                .contains("call void (i32, i32) @juno_fn", "call i32 (i32, i32) @juno_fn")
                .containsPattern("switch i32 %t\\d+, label %interfaceNoTarget");
    }

    @Test
    @DisplayName("Lowers threads on two carriers: safepoints, the runtime lock, barriers and spinlocked wide fields")
    void shouldLowerDualCarrierThreads() throws Exception {
        CompilationResult result = compile("ThreadProgram", THREAD_PROGRAM, copyingClang(), RuntimeConfig.DEFAULT);

        assertThat(result.assembly()).contains("call void () @juno_thread_safepoint()")
                .contains("call void () @juno_thread_backedge()", "call void () @juno_thread_main_exit()")
                .contains("call void () @juno_java_leave()", "call void () @juno_java_return()")
                .contains("  fence seq_cst\n")
                .contains("call i64 (ptr) @juno_wide_load(ptr ", "call void (ptr, i32, i32) @juno_wide_store(ptr ")
                // Safepoints are called only while armed; an idle backedge yields as a program without threads does.
                .containsPattern("= load volatile i32, ptr @juno_safepoint_armed, align 4\n  (%t\\d+) = icmp ne i32 %t\\d+, 0\n"
                        + "  br i1 \\1, label %(safepointArmed\\.\\d+), label %(safepointIdle\\.\\d+)\n\\2:\n"
                        + "  call void \\(\\) @juno_thread_backedge\\(\\)\n  br label %(safepointDone\\.\\d+)\n\\3:\n"
                        + "  call void \\(\\) @juno_backedge_yield\\(\\)\n  br label %\\4\n\\4:\n");
        // A carrier leaving Java spills the registers LLVM keeps references in, before the other carrier may scan.
        assertThat(result.runtimeShim())
                .contains("extern \"C\" void juno_java_pause() {\n  xthal_window_spill();\n  __sync_synchronize();");
    }

    @Test
    @DisplayName("Lowers threads on one carrier without the runtime lock, barriers or wide-field helpers")
    void shouldLowerSingleCarrierThreads() throws Exception {
        RuntimeConfig oneCarrier = new RuntimeConfig(OptionalInt.empty(), OptionalInt.empty(), OptionalInt.of(1));

        CompilationResult result = compile("ThreadProgram", THREAD_PROGRAM, copyingClang(), oneCarrier);

        assertThat(result.assembly()).contains("call void () @juno_thread_safepoint()")
                .contains("call void () @juno_thread_backedge()", "call void () @juno_thread_main_exit()")
                .doesNotContain("juno_java_leave", "fence ", "juno_wide_load", "juno_wide_store");
        assertThat(result.runtimeShim()).doesNotContain("juno_java_pause");
    }

    @Test
    @DisplayName("Brackets LLVM Thumb-2 code for asynchronous preemption")
    void shouldBracketThumb2ThreadCode() throws Exception {
        CompilationResult result = compile("ThreadProgram", THREAD_PROGRAM, UNO_R4, copyingClang());

        assertThat(result.assembly()).contains(".global juno_java_code_start\njuno_java_code_start:")
                .contains(".global juno_java_code_end\njuno_java_code_end:")
                .doesNotContain("juno_thread_safepoint");
    }

    @Test
    @DisplayName("Starts the @Watchdog on entry to main and leaves feeding it to yield() when the program has no threads")
    void shouldStartTheWatchdog() throws Exception {
        String source = """
                import io.github.jabrena.juno.annotations.Watchdog;
                import io.github.jabrena.juno.hardware.serial.Serial;
                import io.github.jabrena.juno.util.Delay;

                @Watchdog(timeoutMillis = 2000)
                public class WatchdogProgram {
                    public static void main(String[] args) {
                        Serial.begin(115200);
                        for (int round = 0; ; round++) {
                            Serial.println(round);
                            Delay.millis(500);
                        }
                    }
                }
                """;

        CompilationResult result = compile("WatchdogProgram", source, copyingClang());

        assertThat(result.assembly()).containsPattern("define internal void @juno_WatchdogProgram_main\\(i32 "
                        + "%argument0\\) [^{]*\\{\nentry:\n(  .*\n)*?  call void \\(\\) @juno_watchdog_begin\\(\\)")
                .contains("call void () @juno_backedge_yield()")
                .doesNotContain("juno_watchdog_refresh");
        assertThat(result.runtimeShim()).contains("juno_watchdog_begin");
    }

    @Test
    @DisplayName("Feeds the @Watchdog on every backedge before the thread safepoint when the program runs threads")
    void shouldFeedTheWatchdogWithThreads() throws Exception {
        String source = THREAD_PROGRAM.replace("public class ThreadProgram {", """
                @io.github.jabrena.juno.annotations.Watchdog(timeoutMillis = 2000)
                public class ThreadProgram {""");

        String module = compile("ThreadProgram", source, copyingClang()).assembly();

        assertThat(module).contains("call void () @juno_watchdog_begin()")
                .containsPattern("call void \\(\\) @juno_watchdog_refresh\\(\\)\n  %t\\d+ = load volatile i32, ptr @juno_safepoint_armed");
    }

    @Test
    @DisplayName("Unwinds exceptions across methods: raise, a pending poll after each throwing call, catch, escape check")
    void shouldPropagateExceptionsAcrossMethods() throws Exception {
        String module = compile("ExceptionProgram", EXCEPTION_PROGRAM, copyingClang()).assembly();

        assertThat(module).contains("@juno_throw_raise(", "@juno_throw_pending()", "@juno_throw_catch(")
                .contains("call void () @juno_throw_check_escape()");
    }

    @Test
    @DisplayName("Leaves the assembly backend's juno_java_pause without a register-window spill")
    void shouldNotSpillOnPauseForTheAssemblyBackend() throws Exception {
        Path classes = CompilerTestSupport.compileJavaWithPreview(temporaryDirectory, "ThreadProgram",
                THREAD_PROGRAM);
        CompilationResult result = new JunoCompiler().compile(new CompilationRequest(
                CompilerTestSupport.classpath(classes), "ThreadProgram", false, Optional.of(NANO_ESP32),
                RuntimeConfig.DEFAULT));

        assertThat(result.runtimeShim()).contains("extern \"C\" void juno_java_pause() {\n  __sync_synchronize();");
    }

    @Test
    @DisplayName("Selects the Thumb-2 LLVM target for UNO R4 WiFi")
    void shouldCompileUnoR4WithTheThumb2Target() throws Exception {
        Path classes = CompilerTestSupport.compileJava(temporaryDirectory, "IntProgram", INT_PROGRAM);
        CompilationResult result = new JunoCompiler().compile(new CompilationRequest(
                CompilerTestSupport.classpath(classes), "IntProgram", false, Optional.of(UNO_R4),
                RuntimeConfig.DEFAULT, Optional.empty(), Optional.empty(), Optional.of(copyingClang())));

        assertThat(result.assembly()).startsWith("# Generated by Juno's LLVM backend (clang -O2 -mcpu=cortex-m4)");
        assertThat(result.assembly()).contains("@juno_stack_pointer").doesNotContain("@llvm.stacksave.p0");
        assertThat(result.runtimeShim()).contains("juno_alloc").doesNotContain("xthal_window_spill");
    }

    @Test
    @DisplayName("Selects the AVR LLVM target for UNO R3")
    void shouldCompileUnoR3WithTheAvrTarget() throws Exception {
        CompilationResult result = compile("IntProgram", INT_PROGRAM, UNO_R3, copyingClang());

        assertThat(result.assembly()).startsWith("# Generated by Juno's LLVM backend (clang -O2 -mmcu=atmega328p)")
                .contains("; Generated by Juno's LLVM backend");
        assertThat(result.runtimeShim()).contains("juno_avr_alloc", "juno_f64", "juno_serial_begin");
    }

    @Test
    @DisplayName("An UNO R3 double-to-float conversion calls the runtime and stores its i32 bits as the float")
    void shouldStoreTheAvrDoubleToFloatBitsAsTheFloatWord() throws Exception {
        CompilationResult result = compile("DoubleToFloat", """
                import io.github.jabrena.juno.hardware.serial.Serial;

                public class DoubleToFloat {
                    private static double value = 2.5;

                    public static void main(String[] args) {
                        Serial.begin(9600);
                        float single = (float) value;
                        Serial.println(single);
                    }
                }
                """, UNO_R3, copyingClang());

        // clang rejected 'bitcast float' of the call's i32 result before: the bits are stored as they come
        assertThat(result.assembly()).containsPattern(
                "(%t\\d+) = call i32 \\(i64\\) @juno_d2f\\(i64 %t\\d+\\)\\n  store i32 \\1, ptr")
                .doesNotContain("fptrunc");
        // and the AVR runtime that defines juno_d2f is linked, or the sketch fails with an undefined reference
        assertThat(result.runtimeShim()).contains("extern \"C\" juno_f32 juno_d2f(juno_f64 value)");
    }

    @Test
    @DisplayName("Compiles an UNO R3 program with a real AVR LLVM toolchain")
    void shouldCompileUnoR3WithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_AVR_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(),
                "JUNO_AVR_LLVM_HOME names no AVR LLVM installation");

        String assembly = compile("AvrProgram", AVR_PROGRAM, UNO_R3, Path.of(home)).assembly();

        assertThat(assembly).startsWith("# Generated by Juno's LLVM backend (clang -O2 -mmcu=atmega328p)")
                .contains(".text");
    }

    @Test
    @DisplayName("Compiles an UNO R4 program with a real Thumb-2 LLVM toolchain")
    void shouldCompileUnoR4WithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_RENESAS_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(),
                "JUNO_RENESAS_LLVM_HOME names no ARM LLVM installation");

        String assembly = compile("IntProgram", INT_PROGRAM, UNO_R4, Path.of(home)).assembly();

        assertThat(assembly).startsWith("# Generated by Juno's LLVM backend (clang -O2 -mcpu=cortex-m4)")
                .containsPattern("\\.syntax\\s+unified")
                .contains(".thumb_func")
                .doesNotContain("xthal_window_spill", ".cfi_");
    }

    @Test
    @DisplayName("Reports a missing clang and clang's own diagnostics as CompileExceptions")
    void shouldReportToolchainFailures() throws Exception {
        LlvmToolchain missing = new LlvmToolchain(temporaryDirectory.resolve("no-llvm"));
        LlvmToolchain failing = new LlvmToolchain(fakeClang("failing", "echo 'error: bad module' >&2; exit 1"));

        assertThatThrownBy(() -> missing.compile("", "xtensa-esp-elf", "esp32s3"))
                .isInstanceOf(CompileException.class)
                .hasMessageContaining("is not an executable");
        assertThatThrownBy(() -> failing.compile("", "xtensa-esp-elf", "esp32s3"))
                .isInstanceOf(CompileException.class)
                .hasMessageContaining("clang rejected the generated LLVM IR", "error: bad module");
    }

    @Test
    @DisplayName("Rejects an LLVM installation with the wrong version")
    void shouldRejectWrongLlvmVersion() throws Exception {
        LlvmToolchain wrongVersion = new LlvmToolchain(
                fakeClang("wrong-version", "18.1.8", "avr arm xtensa", "cat \"$4\" > \"$6\""));

        assertThatThrownBy(() -> wrongVersion.compile("", "avr", "atmega328p"))
                .isInstanceOf(CompileException.class)
                .hasMessageContaining("needs LLVM 22.1.4", "clang version 18.1.8");
    }

    @Test
    @DisplayName("Rejects an LLVM installation without the board target")
    void shouldRejectMissingLlvmTarget() throws Exception {
        LlvmToolchain withoutAvr = new LlvmToolchain(
                fakeClang("without-avr", "22.1.4", "arm xtensa", "cat \"$4\" > \"$6\""));

        assertThatThrownBy(() -> withoutAvr.compile("", "avr", "atmega328p"))
                .isInstanceOf(CompileException.class)
                .hasMessageContaining("does not provide the avr target");
    }

    @Test
    @DisplayName("Compiles to Xtensa assembly the board toolchain accepts, with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("IntProgram", INT_PROGRAM, Path.of(home)).assembly();

        // main keeps its own frame below the entry wrapper's recorded stack top (see LlvmBackend): never inlined.
        assertThat(assembly).contains("entry\ta1,", "callx8", "retw", "juno_IntProgram_main:")
                .doesNotContain(".cfi_");
    }

    @Test
    @DisplayName("Compiles long, float and double code with a real LLVM, without jump tables or out-of-section literals")
    void shouldCompileScalarsWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("ScalarProgram", SCALAR_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw")
                .doesNotContain(".cfi_", ".LJTI", ".rodata.juno_fn");
    }

    @Test
    @DisplayName("Compiles instanceof with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileInstanceOfWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("ShapeProgram", SHAPE_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw").doesNotContain(".LJTI");
    }

    @Test
    @DisplayName("Compiles multi-dimensional arrays with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileMultiDimensionalArraysWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("GridProgram", GRID_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw").doesNotContain(".LJTI");
    }

    @Test
    @DisplayName("Compiles interface and virtual calls with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileInterfaceCallsWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("DispatchProgram", DISPATCH_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw").doesNotContain(".LJTI", ".rodata.juno_fn");
    }

    @Test
    @DisplayName("Compiles lambdas and method references with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileLambdasWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("LambdaProgram", LAMBDA_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw").doesNotContain(".LJTI", ".rodata.juno_fn");
    }

    @Test
    @DisplayName("Compiles dual-carrier threads with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileThreadsWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("ThreadProgram", THREAD_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw", "memw", "juno_thread_safepoint")
                .doesNotContain(".LJTI", ".rodata.juno_fn");
    }

    @Test
    @DisplayName("Compiles cross-method exceptions and a caught division by zero with a real LLVM from JUNO_LLVM_HOME")
    void shouldCompileExceptionsWithARealToolchain() throws Exception {
        String home = System.getenv("JUNO_LLVM_HOME");
        Assumptions.assumeTrue(home != null && !home.isBlank(), "JUNO_LLVM_HOME names no LLVM installation");

        String assembly = compile("ExceptionProgram", EXCEPTION_PROGRAM, Path.of(home)).assembly();

        assertThat(assembly).contains("entry\ta1,", "retw", "juno_throw_pending").doesNotContain(".LJTI");
    }

    private CompilationResult compile(String className, String source, Path llvmHome) throws IOException {
        return compile(className, source, NANO_ESP32, llvmHome, RuntimeConfig.DEFAULT);
    }

    private CompilationResult compile(String className, String source, Path llvmHome, RuntimeConfig runtimeConfig)
            throws IOException {
        return compile(className, source, NANO_ESP32, llvmHome, runtimeConfig);
    }

    private CompilationResult compile(String className, String source, String board, Path llvmHome) throws IOException {
        return compile(className, source, board, llvmHome, RuntimeConfig.DEFAULT);
    }

    private CompilationResult compile(String className, String source, String board, Path llvmHome,
                                      RuntimeConfig runtimeConfig) throws IOException {
        Path classes = CompilerTestSupport.compileJavaWithPreview(temporaryDirectory, className, source);
        return new JunoCompiler().compile(new CompilationRequest(CompilerTestSupport.classpath(classes), className,
                false, Optional.of(board), runtimeConfig, Optional.empty(), Optional.empty(),
                Optional.of(llvmHome)));
    }

    /** An LLVM home whose {@code clang} copies its input (the argument before {@code -o}) to its output. */
    private Path copyingClang() throws IOException {
        return fakeClang("copying", """
                while [ $# -gt 0 ]; do
                  case "$1" in
                    -o) output="$2"; shift 2 ;;
                    *) input="$1"; shift ;;
                  esac
                done
                cat "$input" > "$output"
                """);
    }

    private Path fakeClang(String name, String body) throws IOException {
        return fakeClang(name, "22.1.4", "avr arm xtensa", body);
    }

    private Path fakeClang(String name, String version, String targets, String body) throws IOException {
        Path home = temporaryDirectory.resolve(name);
        Path clang = Files.createDirectories(home.resolve("bin")).resolve("clang");
        Files.writeString(clang, """
                #!/bin/sh
                if [ "$1" = "--version" ]; then
                  echo "clang version %s"
                  exit 0
                fi
                if [ "$1" = "--print-targets" ]; then
                  echo "%s"
                  exit 0
                fi
                %s
                """.formatted(version, targets, body));
        Files.setPosixFilePermissions(clang, PosixFilePermissions.fromString("rwxr-xr-x"));
        return home;
    }
}
