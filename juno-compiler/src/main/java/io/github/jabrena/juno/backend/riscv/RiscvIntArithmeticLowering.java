package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.ir.Condition;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.C;

/**
 * {@code int} arithmetic, conversions and comparisons. RISC-V already does what Java asks for: a shift takes its amount
 * from the low five bits of the register, and {@code MIN_VALUE / -1} is {@code MIN_VALUE} with remainder 0. There are
 * no condition flags: a comparison is a compare-and-branch, so {@link #emitBranchUnless} jumps on the inverse condition.
 *
 * @since 0.3.0
 */
final class RiscvIntArithmeticLowering {
    private final RiscvEmitter riscv;

    RiscvIntArithmeticLowering(RiscvEmitter riscv) {
        this.riscv = riscv;
    }

    void emitBinary(StringBuilder output, FrameLayout frame, IrInstruction.Binary binary) {
        riscv.load(output, frame, A, binary.left());
        riscv.load(output, frame, B, binary.right());
        switch (binary.operation()) {
            case ADD -> emit(output, "add");
            case SUBTRACT -> emit(output, "sub");
            case MULTIPLY -> emit(output, "mul");
            case DIVIDE -> emitDivision(output, frame, "div", binary.right());
            case REMAINDER -> emitDivision(output, frame, "rem", binary.right());
            case SHIFT_LEFT -> emit(output, "sll");
            case SHIFT_RIGHT -> emit(output, "sra");
            case UNSIGNED_SHIFT_RIGHT -> emit(output, "srl");
            case AND -> emit(output, "and");
            case OR -> emit(output, "or");
            case XOR -> emit(output, "xor");
        }
        riscv.store(output, frame, A, binary.target());
    }

    private void emit(StringBuilder output, String instruction) {
        output.append("    ").append(instruction).append(" t0, t0, t1\n");
    }

    /**
     * {@code div}/{@code rem} do not trap on a zero divisor, they return a value. A division the IR did not guard has
     * to panic as it does on every board, so the divisor is checked here unless it is a constant other than 0.
     */
    private void emitDivision(StringBuilder output, FrameLayout frame, String instruction, Value divisor) {
        Integer constant = frame.constant(divisor);
        if (constant == null || constant == 0) {
            String nonZero = riscv.newLabel(".Ldivide");
            output.append("    bnez t1, ").append(nonZero).append('\n');
            riscv.call(output, "juno_panic");
            output.append(nonZero).append(":\n");
        }
        emit(output, instruction);
    }

    void emitUnary(StringBuilder output, FrameLayout frame, IrInstruction.Unary unary) {
        riscv.load(output, frame, A, unary.value());
        output.append(switch (unary.operation()) {
            case NEGATE -> "    neg t0, t0\n";
            case TO_BYTE -> "    slli t0, t0, 24\n    srai t0, t0, 24\n";
            case TO_CHAR -> "    slli t0, t0, 16\n    srli t0, t0, 16\n";
            case TO_SHORT -> "    slli t0, t0, 16\n    srai t0, t0, 16\n";
        });
        riscv.store(output, frame, A, unary.target());
    }

    /** {@code target = left <condition> right ? 1 : 0}. */
    void emitCompare(StringBuilder output, FrameLayout frame, IrInstruction.Compare compare) {
        String done = riscv.newLabel(".Lcompare");
        riscv.loadImmediate(output, C, 0);
        emitBranchUnless(output, frame, compare.condition(), compare.left(), compare.right(), done);
        riscv.loadImmediate(output, C, 1);
        output.append(done).append(":\n");
        riscv.store(output, frame, C, compare.target());
    }

    /**
     * Branches to {@code label} when {@code left <condition> right} does not hold. The label must be within the
     * conditional branch's reach of 4 KiB, so callers hop to a local label next to a {@code j}.
     */
    void emitBranchUnless(StringBuilder output, FrameLayout frame, Condition condition, Value left, Value right,
                          String label) {
        riscv.load(output, frame, A, left);
        riscv.load(output, frame, B, right);
        String instruction = switch (condition) {
            case EQUAL -> "bne t0, t1, ";
            case NOT_EQUAL -> "beq t0, t1, ";
            case LESS_THAN -> "bge t0, t1, ";
            case GREATER_EQUAL -> "blt t0, t1, ";
            case GREATER_THAN -> "bge t1, t0, ";
            case LESS_EQUAL -> "blt t1, t0, ";
        };
        output.append("    ").append(instruction).append(label).append('\n');
    }
}
