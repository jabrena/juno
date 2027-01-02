package io.github.jabrena.juno.backend.runtime;

import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.Intrinsic;
import io.github.jabrena.juno.ir.IrBasicBlock;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.IrMethod;
import io.github.jabrena.juno.ir.IrProgram;
import io.github.jabrena.juno.linker.ScopedValueSupport;
import io.github.jabrena.juno.linker.StructuredTaskSupport;
import io.github.jabrena.juno.linker.ThreadSupport;

import java.util.Map;

/**
 * What every backend needs to know about the concurrency runtime: the generated functions the shim calls back into,
 * and whether a program needs the preemptive scheduler at all.
 *
 * @since 0.1.0
 */
public final class RuntimeEntryPoints {
    /**
     * Where the runtime shim enters generated code: a started task's {@code Runnable} or {@code Callable}, and a
     * {@code ScopedValue.Carrier.call} operation. Each takes one reference and returns nothing or one word.
     */
    public static final Map<MethodRef, String> SYMBOLS = Map.of(
            ThreadSupport.ENTRY_METHOD, "juno_thread_entry",
            StructuredTaskSupport.ENTRY_METHOD, "juno_task_entry",
            StructuredTaskSupport.CONFIGURATION_ENTRY_METHOD, "juno_task_configuration_entry",
            ScopedValueSupport.ENTRY_METHOD, "juno_scoped_call_entry");


    /**
     * Where the program's {@code InputStream} calls go: through the registered-stream table when it registers a
     * board-side stream (an HTTP server's request body, an HTTP client's response body) or has a stream class of its
     * own, straight to the socket when that is its only stream, and otherwise to the SD card's files.
     */
    public InputStreamRoute inputStreamRoute(IrProgram program) {
        boolean registersStream = program.methods().stream().anyMatch(method -> method.blocks().stream()
                .flatMap(block -> block.instructions().stream())
                .anyMatch(instruction -> instruction instanceof IrInstruction.IntrinsicCall call
                        && (call.intrinsic() == Intrinsic.HTTP_SERVER_REQUEST_STREAM
                                || call.intrinsic() == Intrinsic.HTTP_RESPONSE_STREAM
                                || call.intrinsic() == Intrinsic.INPUT_STREAM_IS_OBJECT)));
        registersStream |= program.methods().stream().anyMatch(method -> method.blocks().stream()
                .flatMap(block -> block.instructions().stream())
                .anyMatch(instruction -> instruction instanceof IrInstruction.IntrinsicCall call
                        && call.intrinsic() == Intrinsic.CLASS_GET_RESOURCE_AS_STREAM));
        if (registersStream) {
            return InputStreamRoute.STREAMS;
        }
        return socketStreamsOnly(program) ? InputStreamRoute.SOCKET : InputStreamRoute.SD;
    }

    /**
     * Whether the program reads a socket's input stream and opens no SD card file or stream, so its one shared
     * {@code InputStream.read} can go straight to the socket and the SD runtime (and its RAM) can be left out.
     */
    private boolean socketStreamsOnly(IrProgram program) {
        boolean readsSocket = false;
        for (IrMethod method : program.methods()) {
            for (IrBasicBlock block : method.blocks()) {
                for (IrInstruction instruction : block.instructions()) {
                    if (instruction instanceof IrInstruction.IntrinsicCall call) {
                        if (call.intrinsic() == Intrinsic.SOCKET_GET_INPUT_STREAM) {
                            readsSocket = true;
                        } else if (call.intrinsic().name().startsWith("SD_")
                                && call.intrinsic() != Intrinsic.SD_FILE_READ_BYTES) {
                            return false;
                        }
                    }
                }
            }
        }
        return readsSocket;
    }

    /**
     * Whether the program starts a thread, forks a task or takes a lock, so it needs the preemptive thread runtime.
     */
    public boolean usesThreads(IrProgram program) {
        return program.methods().stream().anyMatch(method -> method.blocks().stream()
                .flatMap(block -> block.instructions().stream())
                .anyMatch(instruction -> instruction instanceof IrInstruction.IntrinsicCall call
                        && switch (call.intrinsic()) {
                            case THREAD_START_VIRTUAL, THREAD_JOIN, THREAD_IS_ALIVE,
                                    TASK_SCOPE_OPEN_DEFAULT, TASK_SCOPE_OPEN, TASK_SCOPE_OPEN_CONFIG,
                                    TASK_SCOPE_OPEN_WITH_CONFIG, TASK_SCOPE_FORK_CALLABLE,
                                    TASK_SCOPE_FORK_RUNNABLE, TASK_SCOPE_JOIN, TASK_SCOPE_IS_CANCELLED, TASK_GET,
                                    TASK_STATE, TASK_EXCEPTION, TASK_SCOPE_CLOSE, TASK_CONFIGURATION_WITH_TIMEOUT,
                                    MONITOR_ENTER, MONITOR_EXIT, REENTRANT_LOCK_NEW, REENTRANT_LOCK_LOCK,
                                    REENTRANT_LOCK_TRY_LOCK, REENTRANT_LOCK_UNLOCK -> true;
                            default -> false;
                        }));
    }

    /**
     * The generated functions, bracketed by {@code juno_java_code_start}/{@code juno_java_code_end} in a program with
     * threads: the Thumb-2 preemption tick only interrupts a thread whose pc lies between them, so the runtime and the
     * core's libraries always run to their next return undisturbed.
     */
    public CharSequence preemptibleCode(boolean usesThreads, CharSequence code) {
        if (!usesThreads) {
            return code;
        }
        return "    .global juno_java_code_start\njuno_java_code_start:\n" + code
                + "\n    .global juno_java_code_end\njuno_java_code_end:\n";
    }
}
