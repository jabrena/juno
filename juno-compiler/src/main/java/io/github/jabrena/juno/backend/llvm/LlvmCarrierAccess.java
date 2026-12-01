package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.ir.Value;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Field accesses that two carriers on two cores must not tear or reorder, as {@code XtensaCarrierAccess} emits them: a
 * {@code long}/{@code double} goes through the runtime's spinlocked {@code juno_wide_load}/{@code juno_wide_store},
 * and a {@code volatile} word access is preceded by a full barrier ({@code fence seq_cst}, {@code memw} on Xtensa).
 * With one carrier it emits nothing: threads then only switch inside calls, which LLVM never moves a memory access
 * across.
 */
final class LlvmCarrierAccess {
    private final LlvmEmitter llvm;
    private final boolean dualCarrier;

    LlvmCarrierAccess(LlvmEmitter llvm, boolean dualCarrier) {
        this.llvm = llvm;
        this.dualCarrier = dualCarrier;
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

    /** The barrier ahead of a word access to a {@code volatile} field, else nothing. */
    void barrier(StringBuilder output, boolean volatileField) {
        if (dualCarrier && volatileField) {
            output.append("  fence seq_cst\n");
        }
    }
}
