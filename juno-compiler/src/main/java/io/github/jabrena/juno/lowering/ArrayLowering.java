package io.github.jabrena.juno.lowering;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.ir.ArrayDeclaration;
import io.github.jabrena.juno.ir.ArrayElementType;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static io.github.jabrena.juno.bytecode.Opcodes.ANEWARRAY;
import static io.github.jabrena.juno.bytecode.Opcodes.ARRAYLENGTH;
import static io.github.jabrena.juno.bytecode.Opcodes.IALOAD;
import static io.github.jabrena.juno.bytecode.Opcodes.IASTORE;
import static io.github.jabrena.juno.bytecode.Opcodes.MULTIANEWARRAY;
import static io.github.jabrena.juno.bytecode.Opcodes.NEWARRAY;

/**
 * Array element loads and stores, array creation and {@code arraylength}. Every array is created with a
 * compile-time-constant length and carries it in a length word in front of its elements. An access to an array whose
 * length is known here gets a constant bounds check and {@code arraylength} resolves at compile time; any other array
 * (a parameter, a field, a returned value) reads the stored length word instead.
 *
 * @since 0.1.0
 */
final class ArrayLowering implements OpcodeGroup {
    private final MethodContext context;
    private final OperandStack stack;
    private final FreshValues values;

    ArrayLowering(MethodContext context) {
        this.context = context;
        this.stack = context.stack();
        this.values = context.values();
    }

    @Override
    public void registerOn(OpcodeTable table) {
        List<ArrayElementType> elementTypes = List.of(ArrayElementType.INT, ArrayElementType.LONG,
                ArrayElementType.FLOAT, ArrayElementType.DOUBLE, ArrayElementType.REFERENCE, ArrayElementType.BYTE,
                ArrayElementType.CHAR, ArrayElementType.SHORT);
        // iaload..saload and iastore..sastore list the element types in the same order.
        for (int index = 0; index < elementTypes.size(); index++) {
            ArrayElementType elementType = elementTypes.get(index);
            table.on(IALOAD + index, instruction -> load(elementType));
            table.on(IASTORE + index, instruction -> store(elementType));
        }
        table.on(NEWARRAY, instruction -> newArray(ArrayElementType.fromAtype(instruction.operandA())
                .orElseThrow(() -> new CompileException(context.at(instruction)
                        + ": unsupported primitive array atype " + instruction.operandA()))));
        table.on(ANEWARRAY, instruction -> newArray(ArrayElementType.REFERENCE));
        table.on(MULTIANEWARRAY, this::newMultiArray);
        table.on(ARRAYLENGTH, this::arrayLength);
    }

    private void arrayLength(Instruction instruction) {
        Value array = stack.pop();
        Integer knownLength = context.facts().knownLength(array);
        if (knownLength != null) {
            stack.pushInt(knownLength);
            return;
        }
        Value length = values.int32();
        context.emit(new IrInstruction.ArrayLength(length, array));
        stack.push(length);
    }

    private void load(ArrayElementType elementType) {
        Value index = stack.pop();
        Value array = stack.pop();
        stack.push(loadElement(elementType, array, index));
    }

    /** The element of {@code array} at {@code index}, bounds-checked; the caller pushes it. */
    Value loadElement(ArrayElementType elementType, Value array, Value index) {
        checkBounds(array, index);
        Value element = values.of(elementType.valueType());
        context.emit(new IrInstruction.ArrayLoad(element, elementType, array, index));
        return element;
    }

    private void store(ArrayElementType elementType) {
        Value element = stack.pop(elementType.valueType());
        Value index = stack.pop();
        Value array = stack.pop();
        storeElement(elementType, array, index, element);
    }

    /** Stores {@code element} at {@code index} of {@code array}, bounds-checked. */
    void storeElement(ArrayElementType elementType, Value array, Value index, Value element) {
        checkBounds(array, index);
        context.emit(new IrInstruction.ArrayStore(elementType, array, index, element));
    }

    private void checkBounds(Value array, Value index) {
        Integer knownLength = context.facts().knownLength(array);
        if (knownLength != null) {
            context.emit(new IrInstruction.BoundsCheck(index, knownLength));
        } else {
            context.emit(new IrInstruction.ArrayBoundsCheck(index, array));
        }
    }

    private void newArray(ArrayElementType elementType) {
        OptionalInt constantLength = stack.popLiteralInt();
        if (constantLength.isPresent()) {
            stack.push(allocate(elementType, constantLength.getAsInt()));
            return;
        }
        Value length = stack.pop();
        Value array = values.int32();
        context.emit(new IrInstruction.DynamicNewArray(array, elementType, length));
        stack.push(array);
    }

    /** A new array of a compile-time length; the caller pushes it. */
    Value allocate(ArrayElementType elementType, int length) {
        Value array = values.int32();
        context.emit(new IrInstruction.NewArray(array, elementType, length));
        context.arrays().add(new ArrayDeclaration(array, elementType, length));
        context.facts().markKnownArray(array, length);
        return array;
    }

    private void newMultiArray(Instruction instruction) {
        List<Integer> sizes = new ArrayList<>();
        for (int dimension = instruction.operandB() - 1; dimension >= 0; dimension--) {
            sizes.addFirst(constantLength(instruction));
        }
        String descriptor = context.constantPool().className(instruction.operandA());
        ArrayElementType leafType = ArrayElementType.fromDescriptor(descriptor.charAt(descriptor.length() - 1))
                .orElseThrow(() -> new CompileException(context.at(instruction)
                        + ": multidimensional object arrays are not supported yet: " + descriptor));
        Value array = values.int32();
        context.emit(new IrInstruction.NewMultiArray(array, leafType, List.copyOf(sizes)));
        context.facts().markKnownArray(array, sizes.getFirst());
        stack.push(array);
    }

    private int constantLength(Instruction site) {
        return stack.popLiteralInt().orElseThrow(() -> new CompileException(context.at(site)
                + ": array length must be a compile-time constant"));
    }
}
