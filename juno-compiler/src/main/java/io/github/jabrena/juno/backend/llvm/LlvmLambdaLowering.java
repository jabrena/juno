package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.classfile.MethodHandleRef;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.Descriptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Lambdas and method references, with the representation every target shares (see {@link ProgramLayout}): a
 * non-capturing lambda is the address of a read-only word holding its type id, and a capturing one an arena object of
 * that type id followed by one word per capture. A call goes straight to the implementation method with the
 * implementation's parameters in order: a constructor reference's new object, then the captures, then the call's own
 * arguments (the frontend keeps {@code long} and {@code double} out of lambda captures and parameters).
 *
 * @since 0.3.0
 */
final class LlvmLambdaLowering {
    private static final int WORD = 4;

    private final LlvmEmitter llvm;
    private final ProgramLayout layout;
    private final LlvmMemoryLowering memory;
    private final Map<MethodRef, String> functionLabels;

    LlvmLambdaLowering(LlvmEmitter llvm, ProgramLayout layout, LlvmMemoryLowering memory,
                       Map<MethodRef, String> functionLabels) {
        this.llvm = llvm;
        this.layout = layout;
        this.memory = memory;
        this.functionLabels = functionLabels;
    }

    void emitCreate(StringBuilder output, IrInstruction.LambdaCreate lambda) {
        if (!lambda.site().isCapturing()) {
            llvm.store(output, llvm.dataAddress(output, layout.lambdaFunctionSymbol(lambda.site())), lambda.target());
            return;
        }
        String reference = memory.newObject(output, lambda.site().syntheticClassName());
        llvm.store(output, reference, lambda.target());
        for (int index = 0; index < lambda.captures().size(); index++) {
            memory.storeObjectWord(output, reference, (index + 1) * WORD, llvm.load(output, lambda.captures().get(index)));
        }
    }

    void emitCall(StringBuilder output, IrInstruction.LambdaCall call) {
        MethodHandleRef implementation = call.site().implementation();
        MethodRef method = implementation.method();
        String label = functionLabels.get(method);
        if (label == null) {
            throw llvm.unsupported("lambda call to unresolved method " + method.displayName());
        }
        boolean constructor = implementation.referenceKind() == MethodHandleRef.REF_NEW_INVOKE_SPECIAL;
        List<String> types = new ArrayList<>();
        List<String> operands = new ArrayList<>();
        if (constructor) {
            Value result = call.target().orElseThrow(
                    () -> llvm.unsupported("constructor reference without a result"));
            String created = memory.newObject(output, method.owner());
            llvm.store(output, created, result);
            types.add("i32");
            operands.add(created);
        }
        String lambda = llvm.load(output, call.arguments().getFirst());
        for (int index = 0; index < call.site().captureTypes().size(); index++) {
            types.add("i32");
            operands.add(memory.loadObjectWord(output, lambda, (index + 1) * WORD));
        }
        for (Value argument : call.arguments().subList(1, call.arguments().size())) {
            types.add(LlvmEmitter.slotType(argument));
            operands.add(llvm.loadAny(output, argument));
        }
        Descriptor descriptor = Descriptor.parse(method.descriptor());
        if (constructor || descriptor.returnsVoid()) {
            llvm.callVoid(output, label, types, operands);
            return;
        }
        String returnType = Descriptor.isLong(descriptor.returnType()) || Descriptor.isDouble(descriptor.returnType())
                ? "i64" : "i32";
        String result = llvm.call(output, returnType, label, types, operands);
        call.target().ifPresent(target -> llvm.storeAny(output, result, target));
    }
}
