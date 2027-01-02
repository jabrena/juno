package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.IntrinsicTarget;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.ir.JunoType;
import io.github.jabrena.juno.ir.Value;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * {@link IntrinsicTarget} for LLVM IR. The intrinsic table emits a shim call before it says whether the result is
 * read, and an LLVM call names its result type, so a call waits as {@link #pending} until the next operation: a
 * {@link #storeResult} makes it an {@code i32} call, a {@link #storeWideResult} an {@code i64} one, anything else (or
 * {@link #flush}) a {@code void} one. The frame layout is ignored, since every value has its own slot. With two
 * carriers the runtime lock brackets a shim call and a barrier is a {@code fence seq_cst}, which Xtensa lowers to
 * {@code memw} and Thumb-2 to {@code dmb}. A call the core hands to another core goes through a
 * {@link LlvmNativeCallStubs stub}, and on AVR every shim call goes through a {@link LlvmAvrShimCalls thunk}.
 *
 * @since 0.3.0
 */
final class LlvmIntrinsicTarget implements IntrinsicTarget {
    private record PendingCall(String function, LlvmEmitter.CArguments arguments) {
    }

    private final LlvmEmitter llvm;
    private final boolean dualCarrier;
    private final String leaveClobber;
    private final LlvmNativeCallStubs stubs;
    private final @Nullable LlvmAvrShimCalls avrShimCalls;
    private @Nullable PendingCall pending;

    /**
     * @param leaveClobber an inline-assembly call emitted right before {@code juno_java_leave}, or empty: on a core
     *                     whose registers a collector on the other carrier cannot see once this carrier left Java, it
     *                     clobbers the callee-saved registers so every value live across the runtime call is in the
     *                     frame, which that collector scans
     * @param stubs        the stubs of the calls handed to another core
     * @param avrShimCalls on AVR, the thunks every shim call goes through; {@code null} on the other cores, which call
     *                     the shim directly
     */
    LlvmIntrinsicTarget(LlvmEmitter llvm, boolean dualCarrier, String leaveClobber, LlvmNativeCallStubs stubs,
                        @Nullable LlvmAvrShimCalls avrShimCalls) {
        this.llvm = llvm;
        this.dualCarrier = dualCarrier;
        this.leaveClobber = leaveClobber;
        this.stubs = stubs;
        this.avrShimCalls = avrShimCalls;
    }

    @Override
    public void emitRuntimeLockEnter(StringBuilder output) {
        flush(output);
        output.append(leaveClobber);
        llvm.callVoid(output, "juno_java_leave");
    }

    @Override
    public void emitRuntimeLockExit(StringBuilder output) {
        flush(output);
        llvm.callVoid(output, "juno_java_return");
    }

    @Override
    public void emitMemoryBarrier(StringBuilder output) {
        flush(output);
        if (dualCarrier) {
            output.append("  fence seq_cst\n");
        }
    }

    @Override
    public void emitShimCall(StringBuilder output, FrameLayout frame, String function, List<WordSource> words) {
        flush(output);
        LlvmEmitter.CArguments arguments = llvm.cArguments(output, words);
        LlvmAvrShimCalls thunks = avrShimCalls;
        pending = thunks == null ? new PendingCall(function, arguments)
                : new PendingCall(thunks.route(output, function, arguments.operands()), LlvmEmitter.CArguments.NONE);
    }

    @Override
    public void emitShimCallThrough(StringBuilder output, FrameLayout frame, String dispatcher, String function,
                                    List<WordSource> words) {
        emitShimCall(output, frame, stubs.through(dispatcher, function, words.size()), words);
    }

    /** Emits the call still waiting for its result, as a {@code void} call. */
    void flush(StringBuilder output) {
        PendingCall call = pending;
        if (call != null) {
            pending = null;
            llvm.callVoid(output, call.function(), call.arguments().types(), call.arguments().operands());
        }
    }

    @Override
    public void storeResult(StringBuilder output, FrameLayout frame, Value target) {
        PendingCall call = pending;
        if (call == null) {
            throw new IllegalStateException("No shim call to take a result from");
        }
        pending = null;
        if (target.type() == JunoType.FLOAT32 && llvm.returnsFloatsInFloatRegisters()) {
            llvm.storeFloat(output, result(output, "float", call), target);
        } else {
            llvm.store(output, result(output, "i32", call), target);
        }
    }

    @Override
    public void storeWideResult(StringBuilder output, FrameLayout frame, Value target) {
        PendingCall call = pending;
        if (call == null) {
            throw new IllegalStateException("No shim call to take a result from");
        }
        pending = null;
        llvm.storeWide(output, result(output, "i64", call), target);
    }

    private String result(StringBuilder output, String type, PendingCall call) {
        return llvm.call(output, type, call.function(), call.arguments().types(), call.arguments().operands());
    }

    @Override
    public void copy(StringBuilder output, FrameLayout frame, Value source, Value target) {
        flush(output);
        llvm.store(output, llvm.load(output, source), target);
    }

    @Override
    public void storeImmediate(StringBuilder output, FrameLayout frame, int value, Value target) {
        flush(output);
        llvm.store(output, Integer.toString(value), target);
    }

    @Override
    public void storeObjectWord(StringBuilder output, FrameLayout frame, Value object, int offset, Value value) {
        flush(output);
        String address = llvm.address(output, llvm.load(output, object), offset);
        String word = llvm.load(output, value);
        output.append("  store i32 ").append(word).append(", ptr ").append(address)
                .append(", align 4\n");
    }

    @Override
    public void loadObjectWord(StringBuilder output, FrameLayout frame, Value object, int offset,
                               Optional<Value> target) {
        flush(output);
        String address = llvm.address(output, llvm.load(output, object), offset);
        String word = llvm.temporary();
        output.append("  ").append(word).append(" = load volatile i32, ptr ").append(address).append(", align 4\n");
        target.ifPresent(value -> llvm.store(output, word, value));
    }

    @Override
    public CompileException unsupported(String detail) {
        return llvm.unsupported(detail);
    }
}
