package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.ir.BinaryOp;
import io.github.jabrena.juno.ir.Condition;
import io.github.jabrena.juno.ir.IrInstruction;

/**
 * {@code int} arithmetic, conversions and comparisons with Java's semantics, never LLVM's undefined behavior: adds,
 * subtracts and multiplies carry no {@code nsw} flag, so they wrap; a shift amount is masked to its low five bits; and
 * a division never reaches {@code sdiv} with a zero divisor (it panics first, as on every board) or with
 * {@code MIN_VALUE / -1}, which Java defines as {@code MIN_VALUE} with remainder 0. {@code long} arithmetic reuses
 * the same rules on {@code i64} operands through {@link #arithmetic}.
 *
 * @since 0.3.0
 */
final class LlvmIntArithmeticLowering {
    private final LlvmEmitter llvm;

    LlvmIntArithmeticLowering(LlvmEmitter llvm) {
        this.llvm = llvm;
    }

    void emitBinary(StringBuilder output, IrInstruction.Binary binary) {
        String result = arithmetic(output, "i32", binary.operation(), llvm.load(output, binary.left()),
                llvm.load(output, binary.right()));
        llvm.store(output, result, binary.target());
    }

    /**
     * {@code left <operation> right} on {@code i32} or {@code i64} operands, the shift amount already widened to
     * {@code type}.
     */
    String arithmetic(StringBuilder output, String type, BinaryOp operation, String left, String right) {
        return switch (operation) {
            case ADD -> operation(output, type, "add", left, right);
            case SUBTRACT -> operation(output, type, "sub", left, right);
            case MULTIPLY -> operation(output, type, "mul", left, right);
            case DIVIDE -> division(output, type, "sdiv", left, right);
            case REMAINDER -> division(output, type, "srem", left, right);
            case SHIFT_LEFT -> operation(output, type, "shl", left, shiftAmount(output, type, right));
            case SHIFT_RIGHT -> operation(output, type, "ashr", left, shiftAmount(output, type, right));
            case UNSIGNED_SHIFT_RIGHT -> operation(output, type, "lshr", left, shiftAmount(output, type, right));
            case AND -> operation(output, type, "and", left, right);
            case OR -> operation(output, type, "or", left, right);
            case XOR -> operation(output, type, "xor", left, right);
        };
    }

    String operation(StringBuilder output, String type, String instruction, String left, String right) {
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = ").append(instruction).append(' ').append(type).append(' ')
                .append(left).append(", ").append(right).append('\n');
        return result;
    }

    /** Java uses only the low five ({@code int}) or six ({@code long}) bits of a shift amount. */
    private String shiftAmount(StringBuilder output, String type, String amount) {
        return operation(output, type, "and", amount, type.equals("i64") ? "63" : "31");
    }

    /**
     * Panics on a zero divisor, then divides by 1 in place of -1 and picks Java's result for -1 afterwards: the
     * negated dividend for a quotient, 0 for a remainder.
     */
    private String division(StringBuilder output, String type, String instruction, String left, String right) {
        String isZero = llvm.temporary();
        String divide = llvm.newLabel("divide");
        String byZero = llvm.newLabel("divideByZero");
        output.append("  ").append(isZero).append(" = icmp eq ").append(type).append(' ').append(right)
                .append(", 0\n")
                .append("  br i1 ").append(isZero).append(", label %").append(byZero).append(", label %")
                .append(divide).append('\n')
                .append(byZero).append(":\n");
        llvm.callNoReturn(output, "juno_panic");
        output.append(divide).append(":\n");
        String isMinusOne = llvm.temporary();
        String divisor = llvm.temporary();
        output.append("  ").append(isMinusOne).append(" = icmp eq ").append(type).append(' ').append(right)
                .append(", -1\n")
                .append("  ").append(divisor).append(" = select i1 ").append(isMinusOne).append(", ").append(type)
                .append(" 1, ").append(type).append(' ').append(right).append('\n');
        String general = operation(output, type, instruction, left, divisor);
        String byMinusOne = instruction.equals("sdiv") ? operation(output, type, "sub", "0", left) : "0";
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = select i1 ").append(isMinusOne).append(", ").append(type)
                .append(' ').append(byMinusOne).append(", ").append(type).append(' ').append(general).append('\n');
        return result;
    }

    void emitUnary(StringBuilder output, IrInstruction.Unary unary) {
        String value = llvm.load(output, unary.value());
        String result = switch (unary.operation()) {
            case NEGATE -> operation(output, "i32", "sub", "0", value);
            case TO_BYTE -> narrow(output, value, "i8", "sext");
            case TO_CHAR -> narrow(output, value, "i16", "zext");
            case TO_SHORT -> narrow(output, value, "i16", "sext");
        };
        llvm.store(output, result, unary.target());
    }

    private String narrow(StringBuilder output, String value, String type, String extension) {
        String truncated = llvm.temporary();
        String result = llvm.temporary();
        output.append("  ").append(truncated).append(" = trunc i32 ").append(value).append(" to ").append(type)
                .append('\n')
                .append("  ").append(result).append(" = ").append(extension).append(' ').append(type).append(' ')
                .append(truncated).append(" to i32\n");
        return result;
    }

    /** {@code target = left <condition> right ? 1 : 0}. */
    void emitCompare(StringBuilder output, IrInstruction.Compare compare) {
        String holds = condition(output, compare.condition(), llvm.load(output, compare.left()),
                llvm.load(output, compare.right()));
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = zext i1 ").append(holds).append(" to i32\n");
        llvm.store(output, result, compare.target());
    }

    /** An {@code i1} that holds when {@code left <condition> right}. */
    String condition(StringBuilder output, Condition condition, String left, String right) {
        String predicate = switch (condition) {
            case EQUAL -> "eq";
            case NOT_EQUAL -> "ne";
            case LESS_THAN -> "slt";
            case GREATER_EQUAL -> "sge";
            case GREATER_THAN -> "sgt";
            case LESS_EQUAL -> "sle";
        };
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = icmp ").append(predicate).append(" i32 ").append(left)
                .append(", ").append(right).append('\n');
        return result;
    }
}
