package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.ir.Value;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.C;

/**
 * Field accesses that two carriers on two cores must not tear or reorder: a {@code long}/{@code double} goes through
 * the runtime's spinlocked {@code juno_wide_load}/{@code juno_wide_store}, and a {@code volatile} word access is
 * preceded by the core's memory barrier ({@code fence}). With one carrier it emits nothing and handles nothing, so
 * the plain accesses stay as they were.
 *
 * @since 0.3.0
 */
final class RiscvCarrierAccess {
    private final RiscvEmitter riscv;
    private final boolean dualCarrier;
    private final String memoryBarrier;

    RiscvCarrierAccess(RiscvEmitter riscv, boolean dualCarrier, String memoryBarrierInstruction) {
        this.riscv = riscv;
        this.dualCarrier = dualCarrier;
        this.memoryBarrier = dualCarrier && !memoryBarrierInstruction.isEmpty()
                ? "    " + memoryBarrierInstruction + "\n" : "";
    }

    /**
     * Loads the wide field {@code offset} bytes into the object {@code t0} points at into {@code target}; false when
     * the plain two-word load applies.
     */
    boolean loadWide(StringBuilder output, FrameLayout frame, int offset, Value target) {
        if (!dualCarrier || !target.type().isWide()) return false;
        fieldAddress(output, offset);
        riscv.call(output, "juno_wide_load");
        riscv.store64(output, frame, "a0", "a1", target);
        return true;
    }

    /**
     * Stores the wide value held in {@code t1}/{@code a0} into the field {@code offset} bytes into the object
     * {@code t0} points at; false when plain.
     */
    boolean storeWide(StringBuilder output, int offset) {
        if (!dualCarrier) return false;
        output.append("    mv a2, ").append(C).append('\n')
                .append("    mv a1, ").append(B).append('\n');
        fieldAddress(output, offset);
        output.append("    call juno_wide_store\n");
        return true;
    }

    /** {@code a0} = the field's address: {@code t0} plus {@code offset}, which is at most an {@code lw} reach. */
    private void fieldAddress(StringBuilder output, int offset) {
        if (offset == 0) {
            output.append("    mv a0, ").append(A).append('\n');
        } else {
            output.append("    addi a0, ").append(A).append(", ").append(offset).append('\n');
        }
    }

    /** The barrier ahead of a word access to a {@code volatile} field, else nothing. */
    String barrier(boolean volatileField) {
        return volatileField ? memoryBarrier : "";
    }
}
