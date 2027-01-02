package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.ir.FloatBinaryOp;
import io.github.jabrena.juno.ir.IrInstruction;

import java.util.List;
import java.util.Set;

/**
 * {@code long}, {@code float} and {@code double} instructions as native LLVM operations, where the assembly backends
 * call shim helpers ({@code juno_ladd}, {@code juno_fadd}, ...): LLVM then optimizes across them, and lowers
 * {@code double} and the 64-bit divisions to the toolchain's soft-float and libgcc routines itself. Each operation
 * keeps Java's semantics: {@code long} arithmetic follows the {@code int} rules on {@code i64}
 * ({@link LlvmIntArithmeticLowering#arithmetic}); no floating-point operation carries a fast-math flag, so results
 * round as IEEE 754 requires ({@code clang -ffp-contract=off} keeps a multiply-add from fusing); a comparison yields
 * {@code fcmpl}/{@code fcmpg}'s NaN result; a conversion to an integer saturates and maps NaN to 0
 * ({@code llvm.fptosi.sat}); and {@code %} is {@code frem}, C's {@code fmod}, which is Java's remainder. Where a
 * carrier lacks a double-precision FPU but runs code linked against a libm built for one (the Portenta H7's
 * Cortex-M4), a {@code double} remainder calls the runtime's {@code juno_drem} instead, which works on the bits.
 *
 * @since 0.3.0
 */
final class LlvmWideArithmeticLowering {
    private final LlvmEmitter llvm;
    private final LlvmIntArithmeticLowering ints;
    private final Architecture architecture;
    private final Set<ShimFeature> features;
    private final boolean runtimeDoubleRemainder;

    /**
     * @param runtimeDoubleRemainder whether a {@code double} remainder calls the runtime's {@code juno_drem} rather
     *                               than libm's {@code fmod}
     */
    LlvmWideArithmeticLowering(LlvmEmitter llvm, LlvmIntArithmeticLowering ints, Architecture architecture,
            Set<ShimFeature> features, boolean runtimeDoubleRemainder) {
        this.llvm = llvm;
        this.ints = ints;
        this.architecture = architecture;
        this.features = features;
        this.runtimeDoubleRemainder = runtimeDoubleRemainder;
    }

    void emit(StringBuilder output, IrInstruction instruction) {
        switch (instruction) {
            case IrInstruction.LongBinary binary -> llvm.storeLong(output, ints.arithmetic(output, "i64",
                    binary.operation(), llvm.loadLong(output, binary.leftLow(), binary.leftHigh()),
                    llvm.loadLong(output, binary.rightLow(), binary.rightHigh())), binary.targetLow(),
                    binary.targetHigh());
            case IrInstruction.LongShift shift -> {
                String value = llvm.loadLong(output, shift.valueLow(), shift.valueHigh());
                String amount = llvm.cast(output, "zext", "i32", llvm.load(output, shift.shiftAmount()), "i64");
                llvm.storeLong(output, ints.arithmetic(output, "i64", shift.operation(), value, amount),
                        shift.targetLow(), shift.targetHigh());
            }
            case IrInstruction.LongNegate negate -> llvm.storeLong(output, ints.operation(output, "i64", "sub", "0",
                    llvm.loadLong(output, negate.valueLow(), negate.valueHigh())), negate.targetLow(),
                    negate.targetHigh());
            case IrInstruction.LongCompare compare -> llvm.store(output, threeWay(output, "icmp", "sgt", "slt", "i64",
                    llvm.loadLong(output, compare.leftLow(), compare.leftHigh()),
                    llvm.loadLong(output, compare.rightLow(), compare.rightHigh())), compare.target());
            case IrInstruction.IntToLong widen -> {
                // The low half is the value unchanged, the high half its sign copied into every bit.
                String value = llvm.load(output, widen.value());
                llvm.store(output, value, widen.targetLow());
                llvm.store(output, ints.operation(output, "i32", "ashr", value, "31"), widen.targetHigh());
            }
            case IrInstruction.LongToInt narrow -> llvm.store(output, llvm.load(output, narrow.valueLow()),
                    narrow.target());
            case IrInstruction.FloatConst constant -> llvm.store(output,
                    Integer.toString(Float.floatToRawIntBits(constant.value())), constant.target());
            case IrInstruction.FloatBinary binary -> llvm.storeFloat(output, floating(output, "float",
                    binary.operation(), llvm.loadFloat(output, binary.left()), llvm.loadFloat(output, binary.right())),
                    binary.target());
            case IrInstruction.FloatNegate negate -> llvm.storeFloat(output,
                    negated(output, "float", llvm.loadFloat(output, negate.value())), negate.target());
            case IrInstruction.FloatCompare compare -> llvm.store(output, floatingCompare(output, "float",
                    llvm.loadFloat(output, compare.left()), llvm.loadFloat(output, compare.right()),
                    compare.nanResult()), compare.target());
            case IrInstruction.IntToFloat conversion -> llvm.storeFloat(output,
                    llvm.cast(output, "sitofp", "i32", llvm.load(output, conversion.value()), "float"),
                    conversion.target());
            case IrInstruction.FloatToInt conversion -> llvm.store(output,
                    saturated(output, "i32", "float", llvm.loadFloat(output, conversion.value())), conversion.target());
            case IrInstruction.LongToFloat conversion -> llvm.storeFloat(output, llvm.cast(output, "sitofp", "i64",
                    llvm.loadLong(output, conversion.valueLow(), conversion.valueHigh()), "float"),
                    conversion.target());
            case IrInstruction.FloatToLong conversion -> llvm.storeLong(output,
                    saturated(output, "i64", "float", llvm.loadFloat(output, conversion.value())),
                    conversion.targetLow(), conversion.targetHigh());
            case IrInstruction.DoubleConst constant -> llvm.storeWide(output,
                    Long.toString(Double.doubleToRawLongBits(constant.value())), constant.target());
            case IrInstruction.DoubleBinary binary when runtimeDoubleRemainder
                    && binary.operation() == FloatBinaryOp.REMAINDER -> {
                // juno_drem takes and returns the doubles as words, which the i64 slots already hold.
                features.add(ShimFeature.DOUBLE);
                llvm.storeWide(output, llvm.call(output, "i64", "juno_drem", List.of("i64", "i64"),
                        List.of(llvm.loadWide(output, binary.left()), llvm.loadWide(output, binary.right()))),
                        binary.target());
            }
            case IrInstruction.DoubleBinary binary -> llvm.storeDouble(output, floating(output, "double",
                    binary.operation(), llvm.loadDouble(output, binary.left()),
                    llvm.loadDouble(output, binary.right())), binary.target());
            case IrInstruction.DoubleNegate negate -> llvm.storeDouble(output,
                    negated(output, "double", llvm.loadDouble(output, negate.value())), negate.target());
            case IrInstruction.DoubleCompare compare -> llvm.store(output, floatingCompare(output, "double",
                    llvm.loadDouble(output, compare.left()), llvm.loadDouble(output, compare.right()),
                    compare.nanResult()), compare.target());
            case IrInstruction.IntToDouble conversion -> llvm.storeDouble(output,
                    llvm.cast(output, "sitofp", "i32", llvm.load(output, conversion.value()), "double"),
                    conversion.target());
            case IrInstruction.DoubleToInt conversion -> llvm.store(output,
                    saturated(output, "i32", "double", llvm.loadDouble(output, conversion.value())),
                    conversion.target());
            case IrInstruction.FloatToDouble conversion -> llvm.storeDouble(output,
                    llvm.cast(output, "fpext", "float", llvm.loadFloat(output, conversion.value()), "double"),
                    conversion.target());
            case IrInstruction.DoubleToFloat conversion -> {
                String value = llvm.loadDouble(output, conversion.value());
                if (architecture == Architecture.AVR) {
                    // The AVR runtime returns the float's bits as an i32, already the word a float slot holds;
                    // avr-gcc's libgcc has no binary64 truncation for fptrunc to call.
                    features.add(ShimFeature.DOUBLE);
                    llvm.store(output, llvm.call(output, "i32", "juno_d2f", List.of("i64"),
                            List.of(llvm.cast(output, "bitcast", "double", value, "i64"))), conversion.target());
                } else {
                    llvm.storeFloat(output, llvm.cast(output, "fptrunc", "double", value, "float"),
                            conversion.target());
                }
            }
            case IrInstruction.LongToDouble conversion -> llvm.storeDouble(output, llvm.cast(output, "sitofp", "i64",
                    llvm.loadLong(output, conversion.valueLow(), conversion.valueHigh()), "double"),
                    conversion.target());
            case IrInstruction.DoubleToLong conversion -> llvm.storeLong(output,
                    saturated(output, "i64", "double", llvm.loadDouble(output, conversion.value())),
                    conversion.targetLow(), conversion.targetHigh());
            default -> throw llvm.unsupported(instruction.getClass().getSimpleName());
        }
    }

    private String floating(StringBuilder output, String type, FloatBinaryOp operation, String left, String right) {
        String instruction = switch (operation) {
            case ADD -> "fadd";
            case SUBTRACT -> "fsub";
            case MULTIPLY -> "fmul";
            case DIVIDE -> "fdiv";
            case REMAINDER -> "frem";
        };
        return ints.operation(output, type, instruction, left, right);
    }

    /** Flips the sign bit, as Java's unary minus does, NaN and zero included. */
    private String negated(StringBuilder output, String type, String value) {
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = fneg ").append(type).append(' ').append(value).append('\n');
        return result;
    }

    /** {@code fcmpl}/{@code fcmpg}: -1, 0 or 1, or {@code nanResult} when either operand is NaN. */
    private String floatingCompare(StringBuilder output, String type, String left, String right, int nanResult) {
        String ordered = threeWay(output, "fcmp", "ogt", "olt", type, left, right);
        String unordered = llvm.temporary();
        String result = llvm.temporary();
        output.append("  ").append(unordered).append(" = fcmp uno ").append(type).append(' ').append(left)
                .append(", ").append(right).append('\n')
                .append("  ").append(result).append(" = select i1 ").append(unordered).append(", i32 ")
                .append(nanResult).append(", i32 ").append(ordered).append('\n');
        return result;
    }

    /** {@code (left > right) - (left < right)} as an {@code i32}, with the given comparison and predicates. */
    private String threeWay(StringBuilder output, String comparison, String greater, String less, String type,
                            String left, String right) {
        String above = llvm.temporary();
        String below = llvm.temporary();
        output.append("  ").append(above).append(" = ").append(comparison).append(' ').append(greater).append(' ')
                .append(type).append(' ').append(left).append(", ").append(right).append('\n')
                .append("  ").append(below).append(" = ").append(comparison).append(' ').append(less).append(' ')
                .append(type).append(' ').append(left).append(", ").append(right).append('\n');
        return ints.operation(output, "i32", "sub", llvm.cast(output, "zext", "i1", above, "i32"),
                llvm.cast(output, "zext", "i1", below, "i32"));
    }

    /** Java's floating-point to integer conversion: saturating, NaN to 0. */
    private String saturated(StringBuilder output, String integer, String floating, String value) {
        String suffix = floating.equals("float") ? "f32" : "f64";
        return llvm.call(output, integer, "llvm.fptosi.sat." + integer + "." + suffix, List.of(floating),
                List.of(value));
    }
}
