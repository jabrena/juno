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
 * caches what the Cortex-M4 writes) also calls its acquire function before a {@code volatile} load. With one carrier it
 * emits nothing: threads then only switch inside calls, which LLVM never moves a memory access across.
 */
final class LlvmCarrierAccess {
    private final LlvmEmitter llvm;
    private final boolean dualCarrier;
    private final Optional<String> loadAcquire;

    /** @param loadAcquire the function called before a {@code volatile} load with two carriers, if the core has one */
    LlvmCarrierAccess(LlvmEmitter llvm, boolean dualCarrier, Optional<String> loadAcquire) {
        this.llvm = llvm;
        this.dualCarrier = dualCarrier;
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

    /** The barrier ahead of a word store to a {@code volatile} field, else nothing. */
    void barrier(StringBuilder output, boolean volatileField) {
        if (dualCarrier && volatileField) {
            output.append("  fence seq_cst\n");
        }
    }

    /** The barrier, and the core's acquire, ahead of a word load from a {@code volatile} field, else nothing. */
    void loadBarrier(StringBuilder output, boolean volatileField) {
        barrier(output, volatileField);
        if (dualCarrier && volatileField) {
            loadAcquire.ifPresent(function -> llvm.callVoid(output, function));
        }
    }
}
