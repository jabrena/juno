package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.classfile.MethodHandleRef;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.WORD;

/**
 * Lambdas and method references, with the representation every target shares (see {@link ProgramLayout}): a
 * non-capturing lambda is the address of a read-only word holding its type id, and a capturing one an arena object of
 * that type id followed by one word per capture. A call goes straight to the implementation method, its argument
 * words (see {@link RiscvEmitter#emitJavaCall}) in the implementation's parameter order: a constructor reference's new
 * object, then the captures, then the call's own arguments.
 *
 * @since 0.3.0
 */
final class RiscvLambdaLowering {
    private final RiscvEmitter riscv;
    private final ProgramLayout layout;
    private final RiscvMemoryLowering memory;
    private final Map<MethodRef, String> functionLabels;

    RiscvLambdaLowering(RiscvEmitter riscv, ProgramLayout layout, RiscvMemoryLowering memory,
                         Map<MethodRef, String> functionLabels) {
        this.riscv = riscv;
        this.layout = layout;
        this.memory = memory;
        this.functionLabels = functionLabels;
    }

    void emitCreate(StringBuilder output, FrameLayout frame, IrInstruction.LambdaCreate lambda) {
        if (!lambda.site().isCapturing()) {
            riscv.loadAddress(output, A, layout.lambdaFunctionSymbol(lambda.site()));
            riscv.store(output, frame, A, lambda.target());
            return;
        }
        memory.emitNewObject(output, frame, lambda.site().syntheticClassName(), lambda.target());
        for (int index = 0; index < lambda.captures().size(); index++) {
            riscv.load(output, frame, A, lambda.target());
            riscv.load(output, frame, B, lambda.captures().get(index));
            riscv.storeWordAt(output, B, A, (index + 1) * WORD);
        }
    }

    void emitCall(StringBuilder output, FrameLayout frame, IrInstruction.LambdaCall call) {
        MethodHandleRef implementation = call.site().implementation();
        boolean constructor = implementation.referenceKind() == MethodHandleRef.REF_NEW_INVOKE_SPECIAL;
        List<RiscvEmitter.JavaWord> words = new ArrayList<>();
        if (constructor) {
            Value result = call.target().orElseThrow(
                    () -> Architecture.RISCV32.unsupported("constructor reference without a result"));
            memory.emitNewObject(output, frame, implementation.method().owner(), result);
            words.addAll(riscv.javaWords(List.of(new WordSource.FromValue(result))));
        }
        Value lambdaReference = call.arguments().getFirst();
        for (int index = 0; index < call.site().captureTypes().size(); index++) {
            words.add(capture(lambdaReference, index));
        }
        words.addAll(riscv.javaWords(WordSource.argumentWords(call.arguments().subList(1, call.arguments().size()))));
        String label = functionLabels.get(implementation.method());
        if (label == null) {
            throw Architecture.RISCV32.unsupported("lambda call to unresolved method "
                    + implementation.method().displayName());
        }
        riscv.emitJavaCall(output, frame, label, words);
        if (!constructor) {
            call.target().ifPresent(target -> {
                if (target.type().isWide()) {
                    riscv.store64(output, frame, "a0", "a1", target);
                } else {
                    riscv.store(output, frame, "a0", target);
                }
            });
        }
    }

    /** A capture read out of the lambda object, where it follows the type id. */
    private RiscvEmitter.JavaWord capture(Value lambda, int index) {
        return (output, frame, register) -> {
            riscv.load(output, frame, register, lambda);
            riscv.loadWordAt(output, register, register, (index + 1) * WORD);
        };
    }
}
