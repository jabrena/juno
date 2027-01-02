package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.ir.Value;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Field accesses that two carriers on two cores must not tear or reorder, as {@code XtensaCarrierAccess} emits them: a
 * {@code long}/{@code double} goes through the runtime's spinlocked {@code juno_wide_load}/{@code juno_wide_store},
 * and a {@code volatile} word access is preceded by a full barrier ({@code fence seq_cst}, {@code memw} on Xtensa,
 * {@code dmb} on Thumb-2). A core whose carriers do not share a coherent view of memory (the Portenta H7's Cortex-M7
 * caches what the Cortex-M4 writes) also calls its acquire function before a {@code volatile} load.
 *
 * <p>With one carrier the threads share a core, so only LLVM can reorder what another thread sees. Where they switch
 * only inside calls it does not: LLVM never moves a memory access across those. Where a tick preempts at any
 * instruction, a {@code volatile} access stands between two compiler-only fences, which emit no instruction: LLVM's
 * own {@code volatile} orders an access with other volatile ones only, so it would drop an ordinary store ahead of a
 * {@code volatile} one, or reuse a value loaded before a {@code volatile} load.
 *
 * @since 0.3.0
 */
final class LlvmCarrierAccess {
    private static final String COMPILER_FENCE = "  fence syncscope(\"singlethread\") seq_cst\n";

    private final LlvmEmitter llvm;
    private final boolean dualCarrier;
    private final boolean preemptedAnywhere;
    private final Optional<String> loadAcquire;

    /**
     * @param preemptedAnywhere whether a tick switches this program's threads at any instruction of generated code
     * @param loadAcquire       the function called before a {@code volatile} load with two carriers, if the core has one
     */
    LlvmCarrierAccess(LlvmEmitter llvm, boolean dualCarrier, boolean preemptedAnywhere, Optional<String> loadAcquire) {
        this.llvm = llvm;
        this.dualCarrier = dualCarrier;
        this.preemptedAnywhere = preemptedAnywhere;
        this.loadAcquire = loadAcquire;
    }

    /** Loads the wide field at {@code address} as an {@code i64}; null when the plain load applies. */
    @Nullable String loadWide(StringBuilder output, String address, Value target) {
        if (!dualCarrier || !target.type().isWide()) {
            return null;
        }
        return llvm.call(output, "i64", "juno_wide_load", List.of("ptr"), List.of(address));
    }

    /** Stores the {@code i64} operand {@code wide} into the wide field at {@code address}; false when plain. */
    boolean storeWide(StringBuilder output, String address, Value value, String wide) {
        if (!dualCarrier || !value.type().isWide()) {
            return false;
        }
        // juno_wide_store takes the value as its low and high words.
        llvm.callVoid(output, "juno_wide_store", List.of("ptr", "i32", "i32"),
                List.of(address, llvm.half(output, wide, 0), llvm.half(output, wide, 32)));
        return true;
    }

    /** The barrier ahead of a store to a {@code volatile} field, else nothing. */
    void barrier(StringBuilder output, boolean volatileField) {
        if (dualCarrier && volatileField) {
            output.append("  fence seq_cst\n");
        } else {
            compilerFence(output, volatileField);
        }
    }

    /** The compiler fence after a load or store of a {@code volatile} field, else nothing. */
    void barrierAfter(StringBuilder output, boolean volatileField) {
        if (!dualCarrier) {
            compilerFence(output, volatileField);
        }
    }

    private void compilerFence(StringBuilder output, boolean volatileField) {
        if (preemptedAnywhere && volatileField) {
            output.append(COMPILER_FENCE);
        }
    }

    /** The barrier, and the core's acquire, ahead of a load from a {@code volatile} field, else nothing. */
    void loadBarrier(StringBuilder output, boolean volatileField) {
        barrier(output, volatileField);
        if (dualCarrier && volatileField) {
            loadAcquire.ifPresent(function -> llvm.callVoid(output, function));
        }
    }
}
