package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.ir.BinaryOp;
import io.github.jabrena.juno.ir.FloatBinaryOp;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.C;

/**
 * {@code long}, {@code float} and {@code double} instructions. A {@code long} is a split low/high pair of word
 * slots and a {@code float} its raw IEEE-754 bits in one word, so every nontrivial operation is a call to the same
 * {@code extern "C"} shim helpers the other 32-bit backends use ({@code juno_ladd}, {@code juno_fadd}, ...). Each is
 * a C call ({@link RiscvEmitter#emitCCall}), which moves {@code float} operands and results through {@code fa}
 * registers: the core is built for a single-precision FPU, and {@code double} helpers compile to libgcc soft-float.
 * Only constants, sign flips and plain word moves stay inline.
 *
 * @since 0.3.0
 */
final class RiscvWideArithmeticLowering {
    private final RiscvEmitter riscv;
    private final Set<ShimFeature> features;

    RiscvWideArithmeticLowering(RiscvEmitter riscv, Set<ShimFeature> features) {
        this.riscv = riscv;
        this.features = features;
    }

    void emit(StringBuilder output, FrameLayout frame, IrInstruction instruction) {
        switch (instruction) {
            case IrInstruction.LongConst constant -> {
                riscv.loadImmediate(output, A, (int) constant.value());
                riscv.store(output, frame, A, constant.targetLow());
                riscv.loadImmediate(output, A, (int) (constant.value() >>> 32));
                riscv.store(output, frame, A, constant.targetHigh());
            }
            case IrInstruction.LongBinary binary -> {
                features.add(ShimFeature.LONG);
                callForLong(output, frame, longHelperFor(binary.operation()), words(binary.leftLow(),
                        binary.leftHigh(), binary.rightLow(), binary.rightHigh()), binary.targetLow(),
                        binary.targetHigh());
            }
            case IrInstruction.LongShift shift -> {
                features.add(ShimFeature.LONG);
                callForLong(output, frame, longShiftHelperFor(shift.operation()), words(shift.valueLow(),
                        shift.valueHigh(), shift.shiftAmount()), shift.targetLow(), shift.targetHigh());
            }
            case IrInstruction.LongNegate negate -> {
                features.add(ShimFeature.LONG);
                callForLong(output, frame, "juno_lneg", words(negate.valueLow(), negate.valueHigh()),
                        negate.targetLow(), negate.targetHigh());
            }
            case IrInstruction.LongCompare compare -> {
                features.add(ShimFeature.LONG);
                callForWord(output, frame, "juno_lcmp", words(compare.leftLow(), compare.leftHigh(),
                        compare.rightLow(), compare.rightHigh()), compare.target());
            }
            case IrInstruction.IntToLong widen -> {
                // The low half is the value unchanged, the high half its sign copied into every bit.
                riscv.load(output, frame, A, widen.value());
                riscv.store(output, frame, A, widen.targetLow());
                output.append("    srai t0, t0, 31\n");
                riscv.store(output, frame, A, widen.targetHigh());
            }
            case IrInstruction.LongToInt narrow -> {
                riscv.load(output, frame, A, narrow.valueLow());
                riscv.store(output, frame, A, narrow.target());
            }
            case IrInstruction.PackLong packed -> {
                riscv.load(output, frame, A, packed.valueLow());
                riscv.load(output, frame, B, packed.valueHigh());
                riscv.store64(output, frame, A, B, packed.target());
            }
            case IrInstruction.UnpackLong unpacked -> {
                riscv.load64(output, frame, A, B, unpacked.value());
                riscv.store(output, frame, A, unpacked.targetLow());
                riscv.store(output, frame, B, unpacked.targetHigh());
            }
            case IrInstruction.FloatConst constant -> {
                riscv.loadImmediate(output, A, Float.floatToRawIntBits(constant.value()));
                riscv.store(output, frame, A, constant.target());
            }
            case IrInstruction.FloatBinary binary -> {
                features.add(ShimFeature.FLOAT);
                callForWord(output, frame, floatHelperFor(binary.operation()), words(binary.left(), binary.right()),
                        binary.target());
            }
            case IrInstruction.FloatNegate negate -> {
                // Flips the sign bit directly; plain negation needs no FPU.
                riscv.load(output, frame, A, negate.value());
                riscv.loadImmediate(output, B, Integer.MIN_VALUE);
                output.append("    xor t0, t0, t1\n");
                riscv.store(output, frame, A, negate.target());
            }
            case IrInstruction.FloatCompare compare -> {
                features.add(ShimFeature.FLOAT);
                callForWord(output, frame, "juno_fcmp", List.of(new WordSource.FromValue(compare.left()),
                        new WordSource.FromValue(compare.right()), new WordSource.Immediate(compare.nanResult())),
                        compare.target());
            }
            case IrInstruction.IntToFloat conversion -> {
                features.add(ShimFeature.FLOAT);
                callForWord(output, frame, "juno_i2f", words(conversion.value()), conversion.target());
            }
            case IrInstruction.FloatToInt conversion -> {
                features.add(ShimFeature.FLOAT);
                callForWord(output, frame, "juno_f2i", words(conversion.value()), conversion.target());
            }
            case IrInstruction.LongToFloat conversion -> {
                features.add(ShimFeature.FLOAT);
                callForWord(output, frame, "juno_l2f", words(conversion.valueLow(), conversion.valueHigh()),
                        conversion.target());
            }
            case IrInstruction.FloatToLong conversion -> {
                features.add(ShimFeature.FLOAT);
                callForLong(output, frame, "juno_f2l", words(conversion.value()), conversion.targetLow(),
                        conversion.targetHigh());
            }
            case IrInstruction.DoubleConst constant -> {
                long bits = Double.doubleToRawLongBits(constant.value());
                riscv.loadImmediate(output, A, (int) bits);
                riscv.loadImmediate(output, B, (int) (bits >>> 32));
                riscv.store64(output, frame, A, B, constant.target());
            }
            case IrInstruction.DoubleBinary binary -> {
                features.add(ShimFeature.DOUBLE);
                callForDouble(output, frame, doubleHelperFor(binary.operation()),
                        concat(doubleWords(binary.left()), doubleWords(binary.right())), binary.target());
            }
            case IrInstruction.DoubleNegate negate -> {
                // The sign bit of a low-word/high-word split double is bit 31 of the high word.
                riscv.load64(output, frame, A, B, negate.value());
                riscv.loadImmediate(output, C, Integer.MIN_VALUE);
                output.append("    xor t1, t1, a0\n");
                riscv.store64(output, frame, A, B, negate.target());
            }
            case IrInstruction.DoubleCompare compare -> {
                features.add(ShimFeature.DOUBLE);
                List<WordSource> operands = concat(doubleWords(compare.left()), doubleWords(compare.right()));
                callForWord(output, frame, "juno_dcmp",
                        concat(operands, List.of(new WordSource.Immediate(compare.nanResult()))), compare.target());
            }
            case IrInstruction.IntToDouble conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForDouble(output, frame, "juno_i2d", words(conversion.value()), conversion.target());
            }
            case IrInstruction.DoubleToInt conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForWord(output, frame, "juno_d2i", doubleWords(conversion.value()), conversion.target());
            }
            case IrInstruction.FloatToDouble conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForDouble(output, frame, "juno_f2d", words(conversion.value()), conversion.target());
            }
            case IrInstruction.DoubleToFloat conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForWord(output, frame, "juno_d2f", doubleWords(conversion.value()), conversion.target());
            }
            case IrInstruction.LongToDouble conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForDouble(output, frame, "juno_l2d", words(conversion.valueLow(), conversion.valueHigh()),
                        conversion.target());
            }
            case IrInstruction.DoubleToLong conversion -> {
                features.add(ShimFeature.DOUBLE);
                callForLong(output, frame, "juno_d2l", doubleWords(conversion.value()), conversion.targetLow(),
                        conversion.targetHigh());
            }
            default -> throw Architecture.RISCV32.unsupported(instruction.getClass().getSimpleName());
        }
    }

    private List<WordSource> words(Value... values) {
        return Arrays.stream(values).<WordSource>map(WordSource.FromValue::new).toList();
    }

    /** A {@code double}'s low then high word, the order the ABI passes it in. */
    private List<WordSource> doubleWords(Value value) {
        return List.of(new WordSource.FromValueLow(value), new WordSource.FromValueHigh(value));
    }

    private List<WordSource> concat(List<WordSource> first, List<WordSource> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }

    private void callForDouble(StringBuilder output, FrameLayout frame, String function, List<WordSource> words,
                               Value target) {
        riscv.emitCCall(output, frame, function, words);
        riscv.store64(output, frame, "a0", "a1", target);
    }

    private void callForWord(StringBuilder output, FrameLayout frame, String function, List<WordSource> words,
                             Value target) {
        riscv.emitCCall(output, frame, function, words);
        riscv.storeCResult(output, frame, target);
    }

    /** Calls {@code function} and splits its {@code int64_t} result in {@code a0}/{@code a1} into two slots. */
    private void callForLong(StringBuilder output, FrameLayout frame, String function, List<WordSource> words,
                             Value targetLow, Value targetHigh) {
        riscv.emitCCall(output, frame, function, words);
        riscv.store(output, frame, "a0", targetLow);
        riscv.store(output, frame, "a1", targetHigh);
    }

    private String longHelperFor(BinaryOp operation) {
        return switch (operation) {
            case ADD -> "juno_ladd";
            case SUBTRACT -> "juno_lsub";
            case MULTIPLY -> "juno_lmul";
            case DIVIDE -> "juno_ldiv";
            case REMAINDER -> "juno_lrem";
            case AND -> "juno_land";
            case OR -> "juno_lor";
            case XOR -> "juno_lxor";
            case SHIFT_LEFT, SHIFT_RIGHT, UNSIGNED_SHIFT_RIGHT ->
                    throw new IllegalStateException("Long shifts use longShiftHelperFor: " + operation);
        };
    }

    private String longShiftHelperFor(BinaryOp operation) {
        return switch (operation) {
            case SHIFT_LEFT -> "juno_lshl";
            case SHIFT_RIGHT -> "juno_lshr";
            case UNSIGNED_SHIFT_RIGHT -> "juno_lushr";
            default -> throw new IllegalStateException("Not a long shift operation: " + operation);
        };
    }

    private String doubleHelperFor(FloatBinaryOp operation) {
        return switch (operation) {
            case ADD -> "juno_dadd";
            case SUBTRACT -> "juno_dsub";
            case MULTIPLY -> "juno_dmul";
            case DIVIDE -> "juno_ddiv";
            case REMAINDER -> "juno_drem";
        };
    }

    private String floatHelperFor(FloatBinaryOp operation) {
        return switch (operation) {
            case ADD -> "juno_fadd";
            case SUBTRACT -> "juno_fsub";
            case MULTIPLY -> "juno_fmul";
            case DIVIDE -> "juno_fdiv";
            case REMAINDER -> "juno_frem";
        };
    }
}
