package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.ir.ArrayElementType;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.ThrowableTypes;

import java.util.ArrayList;
import java.util.List;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.C;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.WORD;

/**
 * Arena objects, their fields, static fields and arrays, with the same layout as on the other targets: an object is
 * its words (a type id first when the program dispatches on it), an array's elements follow a length word, and a
 * {@code long}/{@code double} is a low then a high word.
 *
 * @since 0.3.0
 */
final class RiscvMemoryLowering {
    /** Bytes of the element count stored in front of an array's first element. */
    static final int LENGTH_BYTES = 4;

    private final RiscvEmitter riscv;
    private final ProgramLayout layout;
    private final RiscvCarrierAccess carrierAccess;

    RiscvMemoryLowering(RiscvEmitter riscv, ProgramLayout layout, RiscvCarrierAccess carrierAccess) {
        this.riscv = riscv;
        this.layout = layout;
        this.carrierAccess = carrierAccess;
    }

    void emitNewObject(StringBuilder output, FrameLayout frame, IrInstruction.NewObject object) {
        emitNewObject(output, frame, object.className(), object.target());
    }

    /** Allocates a zero-filled {@code className} object, tags it with its type id and stores it to {@code target}. */
    void emitNewObject(StringBuilder output, FrameLayout frame, String className, Value target) {
        allocate(output, layout.objectSize(className), WORD);
        int classId = layout.throwableClasses().indexOf(className);
        Integer typeId = layout.objectTypeId(className);
        if (classId >= 0) {
            // juno_alloc zero-fills, so the message word already starts out null.
            riscv.loadImmediate(output, B, classId);
            riscv.storeWordAt(output, B, C, ThrowableTypes.CLASS_ID_OFFSET);
        } else if (typeId != null) {
            riscv.loadImmediate(output, B, typeId);
            riscv.storeWordAt(output, B, C, 0);
        }
        riscv.store(output, frame, C, target);
    }

    /** {@code juno_alloc(size, alignment)}; the zero-filled block comes back in {@code a0}. */
    private void allocate(StringBuilder output, int size, int alignment) {
        riscv.loadImmediate(output, "a0", size);
        riscv.loadImmediate(output, "a1", alignment);
        riscv.call(output, "juno_alloc");
    }

    void emitLoadField(StringBuilder output, FrameLayout frame, IrInstruction.LoadField load) {
        riscv.load(output, frame, A, load.receiver());
        loadFrom(output, frame, layout.fieldOffset(load.field()), load.target(), load.field().volatileField());
    }

    void emitStoreField(StringBuilder output, FrameLayout frame, IrInstruction.StoreField store) {
        riscv.load(output, frame, A, store.receiver());
        storeTo(output, frame, layout.fieldOffset(store.field()), store.value(), store.field().volatileField());
    }

    void emitInstanceOf(StringBuilder output, FrameLayout frame, IrInstruction.InstanceOf check) {
        riscv.load(output, frame, A, check.value());
        String nonNull = riscv.newLabel(".LinstanceofNonNull");
        String equal = riscv.newLabel(".LinstanceofEqual");
        String done = riscv.newLabel(".LinstanceofDone");
        output.append("    bnez t0, ").append(nonNull).append('\n');
        riscv.loadImmediate(output, A, 0);
        output.append("    j ").append(done).append('\n');
        output.append(nonNull).append(":\n");
        riscv.loadWordAt(output, B, A, 0);
        riscv.loadImmediate(output, C, check.typeId());
        output.append("    beq t1, a0, ").append(equal).append('\n');
        riscv.loadImmediate(output, A, 0);
        output.append("    j ").append(done).append('\n');
        output.append(equal).append(":\n");
        riscv.loadImmediate(output, A, 1);
        output.append(done).append(":\n");
        riscv.store(output, frame, A, check.target());
    }

    void emitLoadStatic(StringBuilder output, FrameLayout frame, IrInstruction.LoadStatic load) {
        riscv.loadAddress(output, A, layout.staticSymbol(load.field()));
        loadFrom(output, frame, 0, load.target(), load.field().volatileField());
    }

    void emitStoreStatic(StringBuilder output, FrameLayout frame, IrInstruction.StoreStatic store) {
        riscv.loadAddress(output, A, layout.staticSymbol(store.field()));
        storeTo(output, frame, 0, store.value(), store.field().volatileField());
    }

    /** Loads the field {@code offset} bytes into the object {@code t0} points at. */
    private void loadFrom(StringBuilder output, FrameLayout frame, int offset, Value target, boolean volatileField) {
        int reachable = reach(output, offset, target.type().isWide());
        if (carrierAccess.loadWide(output, frame, reachable, target)) return;
        riscv.loadWordAt(output, B, A, reachable);
        if (target.type().isWide()) {
            riscv.loadWordAt(output, C, A, reachable + WORD);
            riscv.store64(output, frame, B, C, target);
        } else {
            output.append(carrierAccess.barrier(volatileField));
            riscv.store(output, frame, B, target);
        }
    }

    /** Stores {@code value} into the field {@code offset} bytes into the object {@code t0} points at. */
    private void storeTo(StringBuilder output, FrameLayout frame, int offset, Value value, boolean volatileField) {
        int reachable = reach(output, offset, value.type().isWide());
        if (value.type().isWide()) {
            riscv.load64(output, frame, B, C, value);
            if (carrierAccess.storeWide(output, reachable)) return;
            riscv.storeWordAt(output, B, A, reachable);
            riscv.storeWordAt(output, C, A, reachable + WORD);
        } else {
            riscv.load(output, frame, B, value);
            output.append(carrierAccess.barrier(volatileField));
            riscv.storeWordAt(output, B, A, reachable);
        }
    }

    /** Moves {@code t0} forward when {@code offset} is beyond {@code lw}'s reach; returns the offset left to use. */
    private int reach(StringBuilder output, int offset, boolean wide) {
        if (offset + (wide ? WORD : 0) <= RiscvEmitter.MAX_OFFSET) {
            return offset;
        }
        riscv.loadImmediate(output, C, offset);
        output.append("    add t0, t0, a0\n");
        return 0;
    }

    void emitIntArrayConst(StringBuilder output, FrameLayout frame, IrInstruction.IntArrayConst array) {
        riscv.loadAddress(output, A, layout.intArraySymbol(array));
        riscv.store(output, frame, A, array.target());
    }

    void emitConstantTableRef(StringBuilder output, FrameLayout frame, IrInstruction.ConstantTableRef table) {
        riscv.loadAddress(output, A, layout.constantTableSymbol(table.table().field()));
        riscv.store(output, frame, A, table.target());
    }

    void emitNewArray(StringBuilder output, FrameLayout frame, IrInstruction.NewArray newArray) {
        allocateArray(output, newArray.length(), elementSize(newArray.elementType()));
        riscv.store(output, frame, C, newArray.target());
    }

    void emitDynamicNewArray(StringBuilder output, FrameLayout frame, IrInstruction.DynamicNewArray newArray) {
        int elementSize = elementSize(newArray.elementType());
        riscv.load(output, frame, C, newArray.length());
        int shift = Integer.numberOfTrailingZeros(elementSize);
        if (shift != 0) {
            output.append("    slli ").append(C).append(", ").append(C).append(", ").append(shift).append('\n');
        }
        output.append("    addi ").append(C).append(", ").append(C).append(", ")
                .append(LENGTH_BYTES).append('\n');
        riscv.loadImmediate(output, "a1", Math.min(elementSize, WORD));
        riscv.call(output, "juno_alloc");
        riscv.load(output, frame, B, newArray.length());
        riscv.storeWordAt(output, B, C, 0);
        output.append("    addi ").append(C).append(", ").append(C).append(", ")
                .append(LENGTH_BYTES).append('\n');
        riscv.store(output, frame, C, newArray.target());
    }

    /** Allocates {@code length} elements behind a stored length word; {@code a0} comes back at the first element. */
    private void allocateArray(StringBuilder output, int length, int elementSize) {
        allocate(output, LENGTH_BYTES + elementSize * length, Math.min(elementSize, WORD));
        riscv.loadImmediate(output, B, length);
        riscv.storeWordAt(output, B, C, 0);
        output.append("    addi a0, a0, ").append(LENGTH_BYTES).append('\n');
    }

    void emitNewMultiArray(StringBuilder output, FrameLayout frame, IrInstruction.NewMultiArray array) {
        allocateArray(output, array.dimensions().getFirst(), WORD);
        riscv.store(output, frame, C, array.target());
        emitNestedArrays(output, frame, array, List.of());
    }

    /** Materializes each reference array in depth-first order, resolving its parent from the root after every call. */
    private void emitNestedArrays(StringBuilder output, FrameLayout frame, IrInstruction.NewMultiArray array,
                                  List<Integer> parentIndexes) {
        int parentDimension = parentIndexes.size();
        if (parentDimension == array.dimensions().size() - 1) {
            return;
        }
        int childLength = array.dimensions().get(parentDimension + 1);
        int childElementSize = parentDimension + 1 == array.dimensions().size() - 1
                ? elementSize(array.leafType()) : WORD;
        for (int index = 0; index < array.dimensions().get(parentDimension); index++) {
            allocateArray(output, childLength, childElementSize);
            loadNestedArray(output, frame, array.target(), parentIndexes);
            riscv.storeWordAt(output, C, A, index * WORD);
            List<Integer> childIndexes = new ArrayList<>(parentIndexes);
            childIndexes.add(index);
            emitNestedArrays(output, frame, array, List.copyOf(childIndexes));
        }
    }

    /** Resolves a reference array through its known compile-time indexes into {@code t0}. */
    private void loadNestedArray(StringBuilder output, FrameLayout frame, Value root, List<Integer> indexes) {
        riscv.load(output, frame, A, root);
        for (int index : indexes) {
            riscv.loadWordAt(output, B, A, index * WORD);
            output.append("    mv t0, t1\n");
        }
    }

    /** Leaves the element's address in {@code t0}, from the array and index values. */
    private void elementAddress(StringBuilder output, FrameLayout frame, Value array, Value index,
                                ArrayElementType type) {
        riscv.load(output, frame, A, array);
        riscv.load(output, frame, B, index);
        switch (elementSize(type)) {
            case 1 -> output.append("    add t0, t0, t1\n");
            case 2 -> output.append("    slli t1, t1, 1\n    add t0, t0, t1\n");
            case 4 -> output.append("    slli t1, t1, 2\n    add t0, t0, t1\n");
            default -> output.append("    slli t1, t1, 3\n    add t0, t0, t1\n");
        }
    }

    void emitArrayLoad(StringBuilder output, FrameLayout frame, IrInstruction.ArrayLoad load) {
        elementAddress(output, frame, load.array(), load.index(), load.elementType());
        switch (load.elementType()) {
            case BYTE -> output.append("    lb t1, 0(t0)\n");
            case CHAR -> output.append("    lhu t1, 0(t0)\n");
            case SHORT -> output.append("    lh t1, 0(t0)\n");
            case INT, REFERENCE, FLOAT -> riscv.loadWordAt(output, B, A, 0);
            case LONG, DOUBLE -> {
                riscv.loadWordAt(output, B, A, 0);
                riscv.loadWordAt(output, C, A, WORD);
                riscv.store64(output, frame, B, C, load.target());
                return;
            }
        }
        riscv.store(output, frame, B, load.target());
    }

    void emitArrayStore(StringBuilder output, FrameLayout frame, IrInstruction.ArrayStore store) {
        elementAddress(output, frame, store.array(), store.index(), store.elementType());
        if (store.value().type().isWide()) {
            riscv.load64(output, frame, B, C, store.value());
            riscv.storeWordAt(output, B, A, 0);
            riscv.storeWordAt(output, C, A, WORD);
            return;
        }
        riscv.load(output, frame, B, store.value());
        switch (store.elementType()) {
            case BYTE -> output.append("    sb t1, 0(t0)\n");
            case CHAR, SHORT -> output.append("    sh t1, 0(t0)\n");
            default -> riscv.storeWordAt(output, B, A, 0);
        }
    }

    /**
     * Panics unless {@code 0 <= index < length}: one unsigned comparison covers both ends, since a negative index
     * reads as a huge unsigned number; a constant index is decided here.
     */
    void emitBoundsCheck(StringBuilder output, FrameLayout frame, IrInstruction.BoundsCheck check) {
        Integer constant = frame.constant(check.index());
        if (constant != null) {
            if (constant < 0 || constant >= check.length()) {
                riscv.call(output, "juno_panic");
            }
            return;
        }
        riscv.load(output, frame, A, check.index());
        riscv.loadImmediate(output, B, check.length());
        panicUnlessBelow(output);
    }

    /** Like {@link #emitBoundsCheck}, against the length word stored in front of the array's elements. */
    void emitArrayBoundsCheck(StringBuilder output, FrameLayout frame, IrInstruction.ArrayBoundsCheck check) {
        riscv.load(output, frame, B, check.array());
        output.append("    addi t1, t1, -").append(LENGTH_BYTES).append('\n');
        riscv.loadWordAt(output, B, B, 0);
        riscv.load(output, frame, A, check.index());
        panicUnlessBelow(output);
    }

    /** Panics unless {@code t0 < t1}, unsigned. */
    private void panicUnlessBelow(StringBuilder output) {
        String ok = riscv.newLabel(".LboundsOk");
        output.append("    bltu t0, t1, ").append(ok).append('\n');
        riscv.call(output, "juno_panic");
        output.append(ok).append(":\n");
    }

    void emitArrayLength(StringBuilder output, FrameLayout frame, IrInstruction.ArrayLength length) {
        riscv.load(output, frame, A, length.array());
        output.append("    addi t0, t0, -").append(LENGTH_BYTES).append('\n');
        riscv.loadWordAt(output, A, A, 0);
        riscv.store(output, frame, A, length.target());
    }

    private int elementSize(ArrayElementType type) {
        return switch (type) {
            case BYTE -> 1;
            case CHAR, SHORT -> 2;
            case INT, REFERENCE, FLOAT -> 4;
            case LONG, DOUBLE -> 8;
        };
    }
}
