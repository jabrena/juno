package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.IntrinsicTarget;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.ir.Value;

import java.util.List;
import java.util.Optional;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.C;

/**
 * {@link IntrinsicTarget} for RISC-V: every runtime function is a C function, called through the {@code ilp32f} ABI.
 *
 * @param memoryBarrier the barrier instruction, or empty when only one carrier runs Java
 * @since 0.3.0
 */
record RiscvIntrinsicTarget(RiscvEmitter riscv, String memoryBarrier) implements IntrinsicTarget {
    @Override
    public void emitRuntimeLockEnter(StringBuilder output) {
        riscv.call(output, "juno_java_leave");
    }

    @Override
    public void emitRuntimeLockExit(StringBuilder output) {
        riscv.call(output, "juno_java_return");
    }

    @Override
    public void emitMemoryBarrier(StringBuilder output) {
        if (!memoryBarrier.isEmpty()) output.append("    ").append(memoryBarrier).append('\n');
    }

    @Override
    public void emitShimCall(StringBuilder output, FrameLayout frame, String function, List<WordSource> words) {
        riscv.emitCCall(output, frame, function, words);
    }

    @Override
    public void storeResult(StringBuilder output, FrameLayout frame, Value target) {
        riscv.storeCResult(output, frame, target);
    }

    @Override
    public void storeWideResult(StringBuilder output, FrameLayout frame, Value target) {
        riscv.store64(output, frame, "a0", "a1", target);
    }

    @Override
    public void copy(StringBuilder output, FrameLayout frame, Value source, Value target) {
        riscv.load(output, frame, A, source);
        riscv.store(output, frame, A, target);
    }

    @Override
    public void storeImmediate(StringBuilder output, FrameLayout frame, int value, Value target) {
        riscv.loadImmediate(output, A, value);
        riscv.store(output, frame, A, target);
    }

    @Override
    public void storeObjectWord(StringBuilder output, FrameLayout frame, Value object, int offset, Value value) {
        riscv.load(output, frame, A, object);
        riscv.load(output, frame, B, value);
        riscv.storeWordAt(output, B, A, offset);
    }

    @Override
    public void loadObjectWord(StringBuilder output, FrameLayout frame, Value object, int offset,
                               Optional<Value> target) {
        riscv.load(output, frame, A, object);
        riscv.loadWordAt(output, C, A, offset);
        target.ifPresent(value -> riscv.store(output, frame, C, value));
    }

    @Override
    public CompileException unsupported(String detail) {
        return Architecture.RISCV32.unsupported(detail);
    }
}
