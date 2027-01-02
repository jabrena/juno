package io.github.jabrena.juno.backend.avr;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.ir.ArrayElementType;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.ThrowableTypes;

import java.util.Objects;

/**
 * Objects, arrays and fields on AVR: arena allocation through {@code juno_avr_alloc}, field and element access through
 * Z, and static fields by their absolute address. Fields and elements keep the Thumb-2 layout: four-byte words (a
 * reference's 16 bits sign-extended), eight bytes for a {@code long}/{@code double}.
 *
 * @since 0.1.0
 */
final class AvrMemoryLowering {
    private static final int A = AvrEmitter.A;
    private static final int B = AvrEmitter.B;
    /** Width of the length word stored in front of an array's elements. */
    static final int LENGTH_BYTES = 2;

    private final AvrEmitter avr;
    private final ProgramLayout layout;

    AvrMemoryLowering(AvrEmitter avr, ProgramLayout layout) {
        this.avr = avr;
        this.layout = layout;
    }

    void emitLoadField(StringBuilder output, FrameLayout frame, IrInstruction.LoadField load) {
        avr.loadPointer(output, frame, load.receiver());
        loadFromZ(output, frame, layout.fieldOffset(load.field()), load.target());
    }

    void emitStoreField(StringBuilder output, FrameLayout frame, IrInstruction.StoreField store) {
        storeValueToZ(output, frame, store.value(), () -> avr.loadPointer(output, frame, store.receiver()),
                layout.fieldOffset(store.field()));
    }

    void emitInstanceOf(StringBuilder output, FrameLayout frame, IrInstruction.InstanceOf check) {
        avr.loadPointer(output, frame, check.value());
        avr.load(output, frame, A, check.value());
        avr.testZero(output, A);
        String nonNull = avr.newLabel(".LinstanceofNonNull");
        String done = avr.newLabel(".LinstanceofDone");
        output.append("    brne ").append(nonNull).append('\n');
        avr.loadImmediate(output, A, 0);
        output.append("    rjmp ").append(done).append('\n')
                .append(nonNull).append(":\n");
        avr.loadFromZ(output, A, 0, AvrEmitter.WORD);
        avr.loadImmediate(output, B, check.typeId());
        avr.compareQuads(output, A, B);
        String equal = avr.newLabel(".LinstanceofEqual");
        output.append("    breq ").append(equal).append('\n');
        avr.loadImmediate(output, A, 0);
        output.append("    rjmp ").append(done).append('\n')
                .append(equal).append(":\n");
        avr.loadImmediate(output, A, 1);
        output.append(done).append(":\n");
        avr.store(output, frame, A, check.target());
    }

    void emitLoadStatic(StringBuilder output, FrameLayout frame, IrInstruction.LoadStatic load) {
        String symbol = layout.staticSymbol(load.field());
        loadStatic(output, A, symbol, 0);
        if (load.target().type().isWide()) {
            loadStatic(output, B, symbol, AvrEmitter.WORD);
            avr.store64(output, frame, A, B, load.target());
        } else {
            avr.store(output, frame, A, load.target());
        }
    }

    void emitStoreStatic(StringBuilder output, FrameLayout frame, IrInstruction.StoreStatic store) {
        String symbol = layout.staticSymbol(store.field());
        if (store.value().type().isWide()) {
            avr.load64(output, frame, A, B, store.value());
            storeStatic(output, A, symbol, 0);
            storeStatic(output, B, symbol, AvrEmitter.WORD);
        } else {
            avr.load(output, frame, A, store.value());
            storeStatic(output, A, symbol, 0);
        }
    }

    private void loadStatic(StringBuilder output, int quad, String symbol, int offset) {
        for (int index = 0; index < AvrEmitter.WORD; index++) {
            output.append("    lds ").append(avr.r(quad + index)).append(", ").append(symbol).append('+')
                    .append(offset + index).append('\n');
        }
    }

    private void storeStatic(StringBuilder output, int quad, String symbol, int offset) {
        for (int index = 0; index < AvrEmitter.WORD; index++) {
            output.append("    sts ").append(symbol).append('+').append(offset + index).append(", ")
                    .append(avr.r(quad + index)).append('\n');
        }
    }

    /** Loads {@code target} (one or two words) from Z+{@code offset}. */
    private void loadFromZ(StringBuilder output, FrameLayout frame, int offset, Value target) {
        if (target.type().isWide()) {
            avr.loadFromZ(output, B, offset, 2 * AvrEmitter.WORD);
            avr.store64(output, frame, B, A, target);
        } else {
            avr.loadFromZ(output, A, offset, AvrEmitter.WORD);
            avr.store(output, frame, A, target);
        }
    }

    /** Loads {@code value} first, since reaching a far frame slot can go through X but never Z, then sets Z. */
    void storeValueToZ(StringBuilder output, FrameLayout frame, Value value, Runnable pointZ, int offset) {
        if (value.type().isWide()) {
            avr.load64(output, frame, B, A, value);
            pointZ.run();
            avr.storeToZ(output, B, offset, 2 * AvrEmitter.WORD);
        } else {
            avr.load(output, frame, A, value);
            pointZ.run();
            avr.storeToZ(output, A, offset, AvrEmitter.WORD);
        }
    }

    /** {@code bytes} zeroed arena bytes; the reference comes back in A. */
    void emitAllocate(StringBuilder output, int bytes) {
        avr.loadImmediate(output, A, bytes);
        output.append("    call juno_avr_alloc\n");
    }

    void emitNewObject(StringBuilder output, FrameLayout frame, String className, Value target) {
        emitAllocate(output, layout.objectSize(className));
        int classId = layout.throwableClasses().indexOf(className);
        Integer typeId = layout.objectTypeId(className);
        if (classId >= 0 || typeId != null) {
            output.append("    movw r30, r22\n");
            avr.loadImmediate(output, B, classId >= 0 ? classId : Objects.requireNonNull(typeId));
            avr.storeToZ(output, B, classId >= 0 ? ThrowableTypes.CLASS_ID_OFFSET : 0, AvrEmitter.WORD);
        }
        avr.store(output, frame, A, target);
    }

    /**
     * {@code count} elements of {@code elementSize} bytes behind a {@link #LENGTH_BYTES}-byte length word; the
     * reference to the first element comes back in A.
     */
    void emitAllocateArray(StringBuilder output, int count, int elementSize) {
        emitAllocate(output, LENGTH_BYTES + count * elementSize);
        output.append("    movw r30, r22\n");
        avr.loadImmediate(output, B, count);
        avr.storeToZ(output, B, 0, LENGTH_BYTES);
        output.append("    subi r22, -").append(LENGTH_BYTES).append("\n    sbci r23, -1\n");
    }

    /** Z = the address of {@code array}'s length word, then B = the length, zero-extended to a quad. */
    private void loadLength(StringBuilder output, FrameLayout frame, Value array) {
        avr.loadPointer(output, frame, array);
        output.append("    sbiw r30, ").append(LENGTH_BYTES).append("\n")
                .append("    ld r18, Z+\n    ld r19, Z\n    clr r20\n    clr r21\n");
    }

    void emitArrayLength(StringBuilder output, FrameLayout frame, IrInstruction.ArrayLength length) {
        loadLength(output, frame, length.array());
        avr.store(output, frame, B, length.target());
    }

    void emitArrayBoundsCheck(StringBuilder output, FrameLayout frame, IrInstruction.ArrayBoundsCheck check) {
        String ok = avr.newLabel(".Lbcok");
        avr.load(output, frame, A, check.index());
        loadLength(output, frame, check.array());
        avr.compareQuads(output, A, B);
        output.append("    brlo ").append(ok).append('\n')
                .append("    call juno_panic\n")
                .append(ok).append(":\n");
    }

    void emitNewMultiArray(StringBuilder output, FrameLayout frame, IrInstruction.NewMultiArray array) {
        if (array.dimensions().size() != 2) {
            throw Architecture.AVR.unsupported("array nesting deeper than 2 dimensions: " + array.dimensions());
        }
        int outerCount = array.dimensions().get(0);
        int innerCount = array.dimensions().get(1);
        emitAllocateArray(output, outerCount, AvrEmitter.WORD);
        avr.store(output, frame, A, array.target());
        for (int index = 0; index < outerCount; index++) {
            emitAllocateArray(output, innerCount, elementSize(array.leafType()));
            avr.loadPointer(output, frame, array.target());
            avr.storeToZ(output, A, index * AvrEmitter.WORD, AvrEmitter.WORD);
        }
    }

    /** Z = array + index * {@code size}; the index's low 16 bits are all a 16-bit address space needs. */
    private void pointAtElement(StringBuilder output, FrameLayout frame, Value array, Value index, int size) {
        avr.load(output, frame, B, index);
        for (int shift = size; shift > 1; shift >>= 1) {
            output.append("    lsl r18\n    rol r19\n");
        }
        avr.loadPointer(output, frame, array);
        output.append("    add r30, r18\n    adc r31, r19\n");
    }

    void emitArrayLoad(StringBuilder output, FrameLayout frame, IrInstruction.ArrayLoad load) {
        int size = elementSize(load.elementType());
        pointAtElement(output, frame, load.array(), load.index(), size);
        switch (load.elementType()) {
            case BYTE -> output.append("    ld r22, Z\n    mov r23, r22\n    lsl r23\n    sbc r23, r23\n")
                    .append("    mov r24, r23\n    mov r25, r23\n");
            case CHAR -> output.append("    ld r22, Z\n    ldd r23, Z+1\n    ldi r24, 0\n    ldi r25, 0\n");
            case SHORT -> output.append("    ld r22, Z\n    ldd r23, Z+1\n")
                    .append("    mov r24, r23\n    lsl r24\n    sbc r24, r24\n    mov r25, r24\n");
            case INT, REFERENCE, FLOAT -> avr.loadFromZ(output, A, 0, AvrEmitter.WORD);
            case LONG, DOUBLE -> {
                avr.loadFromZ(output, B, 0, 2 * AvrEmitter.WORD);
                avr.store64(output, frame, B, A, load.target());
                return;
            }
        }
        avr.store(output, frame, A, load.target());
    }

    void emitArrayStore(StringBuilder output, FrameLayout frame, IrInstruction.ArrayStore store) {
        int size = elementSize(store.elementType());
        // The element address goes to the stack slot-free registers first, then the value is loaded around it.
        pointAtElement(output, frame, store.array(), store.index(), size);
        output.append("    movw r20, r30\n");
        if (store.value().type().isWide()) {
            avr.load64(output, frame, 10, 14, store.value());
            output.append("    movw r30, r20\n");
            avr.storeToZ(output, 10, 0, 2 * AvrEmitter.WORD);
            return;
        }
        avr.load(output, frame, A, store.value());
        output.append("    movw r30, r20\n");
        avr.storeToZ(output, A, 0, size);
    }

    /** Panics unless {@code 0 <= index < length}: one unsigned comparison covers both ends. */
    void emitBoundsCheck(StringBuilder output, FrameLayout frame, IrInstruction.BoundsCheck check) {
        Integer constant = frame.constant(check.index());
        if (constant != null) {
            if (constant < 0 || constant >= check.length()) {
                output.append("    call juno_panic\n");
            }
            return;
        }
        String ok = avr.newLabel(".Lbcok");
        avr.load(output, frame, A, check.index());
        avr.loadImmediate(output, B, check.length());
        avr.compareQuads(output, A, B);
        output.append("    brlo ").append(ok).append('\n')
                .append("    call juno_panic\n")
                .append(ok).append(":\n");
    }

    int elementSize(ArrayElementType type) {
        return switch (type) {
            case BYTE -> 1;
            case CHAR, SHORT -> 2;
            case INT, REFERENCE, FLOAT -> 4;
            case LONG, DOUBLE -> 8;
        };
    }
}
