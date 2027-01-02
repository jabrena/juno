package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;

import java.util.Map;
import java.util.TreeMap;

/**
 * Native calls handed to another core through the core's dispatcher (the Portenta H7's {@code juno_native_dispatch}).
 * The dispatcher takes a call's arguments as for a direct call and the function's address in {@code r12}, which LLVM
 * IR cannot set, so generated code calls a stub instead: {@code juno_via_<function>} loads the function's address into
 * {@code r12} and branches to the dispatcher, leaving the arguments, the stack and the return address exactly as the
 * caller set them. Each stub is Thumb-2 assembly appended after clang's output; LLVM sees only an external function,
 * so no optimization can reason about its body.
 *
 * @since 0.3.0
 */
final class LlvmNativeCallStubs {
    /**
     * The most stack argument words the dispatcher copies to the other core, as {@code AsmEmitter} allows and the
     * runtime's {@code JUNO_NATIVE_STACK_WORDS} copies.
     */
    static final int DISPATCHED_STACK_WORDS = 16;
    private static final int REGISTER_WORDS = 4;
    private static final String PREFIX = "juno_via_";

    /** Stub name to the dispatcher it branches to and the function it calls, in name order for deterministic output. */
    private final Map<String, Map.Entry<String, String>> stubs = new TreeMap<>();

    /** The stub that calls {@code function} through {@code dispatcher} with {@code argumentWords} argument words. */
    String through(String dispatcher, String function, int argumentWords) {
        if (argumentWords - REGISTER_WORDS > DISPATCHED_STACK_WORDS) {
            throw new CompileException("Native call " + function + " takes " + argumentWords
                    + " argument words; a call handed to another core takes at most "
                    + (REGISTER_WORDS + DISPATCHED_STACK_WORDS));
        }
        String stub = PREFIX + function;
        stubs.put(stub, Map.entry(dispatcher, function));
        return stub;
    }

    /** Appends every stub used, one section each so the linker drops none that is called and keeps none that is not. */
    void appendTo(StringBuilder assembly) {
        stubs.forEach((stub, call) -> assembly
                .append("\n    .section .text.").append(stub).append(",\"ax\",%progbits\n")
                .append("    .p2align 1\n")
                .append("    .syntax unified\n")
                .append("    .thumb\n")
                .append("    .type ").append(stub).append(", %function\n")
                .append("    .thumb_func\n")
                .append(stub).append(":\n")
                .append("    movw r12, #:lower16:").append(call.getValue()).append('\n')
                .append("    movt r12, #:upper16:").append(call.getValue()).append('\n')
                .append("    b.w ").append(call.getKey()).append('\n')
                .append("    .size ").append(stub).append(", .-").append(stub).append('\n'));
    }
}
