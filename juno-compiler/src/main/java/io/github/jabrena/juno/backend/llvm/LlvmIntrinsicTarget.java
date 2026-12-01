package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.IntrinsicTarget;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.ir.Value;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@link IntrinsicTarget} for LLVM IR. The intrinsic table emits a shim call before it says whether the result is
 * read, and an LLVM call names its result type, so a call waits as {@link #pending} until the next operation: a
 * {@link #storeResult} makes it an {@code i32} call, a {@link #storeWideResult} an {@code i64} one, anything else (or
 * {@link #flush}) a {@code void} one. The frame layout is ignored, since every value has its own slot. With two
 * carriers the runtime lock brackets a shim call and a barrier is a {@code fence seq_cst}, which Xtensa lowers to
 * {@code memw}.
 */
final class LlvmIntrinsicTarget implements IntrinsicTarget {
    private record PendingCall(String function, List<String> arguments) {
    }

    private final LlvmEmitter llvm;
    private final boolean dualCarrier;
    private @Nullable PendingCall pending;

    LlvmIntrinsicTarget(LlvmEmitter llvm, boolean dualCarrier) {
        this.llvm = llvm;
        this.dualCarrier = dualCarrier;
    }

    @Override
    public void emitRuntimeLockEnter(StringBuilder output) {
        flush(output);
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
        List<String> arguments = new ArrayList<>(words.size());
        for (WordSource word : words) {
            arguments.add(llvm.word(output, word));
        }
        pending = new PendingCall(function, List.copyOf(arguments));
    }

    /** Emits the call still waiting for its result, as a {@code void} call. */
    void flush(StringBuilder output) {
        PendingCall call = pending;
        if (call != null) {
            pending = null;
            llvm.callVoid(output, call.function(), call.arguments());
        }
    }

    @Override
    public void storeResult(StringBuilder output, FrameLayout frame, Value target) {
        PendingCall call = pending;
        if (call == null) {
            throw new IllegalStateException("No shim call to take a result from");
        }
        pending = null;
        llvm.store(output, llvm.callWord(output, call.function(), call.arguments()), target);
    }

    @Override
    public void storeWideResult(StringBuilder output, FrameLayout frame, Value target) {
        PendingCall call = pending;
        if (call == null) {
            throw new IllegalStateException("No shim call to take a result from");
        }
        pending = null;
        llvm.storeWide(output, llvm.callWide(output, call.function(), call.arguments()), target);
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
