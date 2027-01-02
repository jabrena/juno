package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.ir.ArrayElementType;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.ThrowableTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * Arena objects, their fields, static fields and arrays, with the layout of the assembly backends: an object is its
 * words (a type id first when the program dispatches on it), an array's elements follow a length word. Arena words
 * are reached through {@code inttoptr}, since a reference is an {@code i32} like every other value; a {@code long} or
 * {@code double} field or element is an {@code i64} at word alignment, its low word first.
 *
 * @since 0.3.0
 */
final class LlvmMemoryLowering {
    /** Bytes of the element count stored in front of an array's first element. */
    private static final int LENGTH_BYTES = 4;
    private static final int WORD = 4;

    private final LlvmEmitter llvm;
    private final ProgramLayout layout;
    private final LlvmCarrierAccess carrierAccess;
    private final String allocationFunction;

    LlvmMemoryLowering(LlvmEmitter llvm, ProgramLayout layout, LlvmCarrierAccess carrierAccess,
                       String allocationFunction) {
        this.llvm = llvm;
        this.layout = layout;
        this.carrierAccess = carrierAccess;
        this.allocationFunction = allocationFunction;
    }

    /** Allocates a zero-filled object and tags it with its throwable class id or dispatch type id. */
    void emitNewObject(StringBuilder output, IrInstruction.NewObject object) {
        llvm.store(output, newObject(output, object.className()), object.target());
    }

    /** Allocates a zero-filled {@code className} object, tags it, and returns its reference. */
    String newObject(StringBuilder output, String className) {
        String reference = llvm.callWord(output, allocationFunction,
                List.of(Integer.toString(layout.objectSize(className)), Integer.toString(WORD)));
        int classId = layout.throwableClasses().indexOf(className);
        Integer typeId = layout.objectTypeId(className);
        if (classId >= 0) {
            storeWord(output, llvm.address(output, reference, ThrowableTypes.CLASS_ID_OFFSET),
                    Integer.toString(classId), false);
        } else if (typeId != null) {
            storeWord(output, llvm.address(output, reference, 0), Integer.toString(typeId), false);
        }
        return reference;
    }

    /** The word {@code offset} bytes into the object {@code reference}, a word operand, points at. */
    String loadObjectWord(StringBuilder output, String reference, int offset) {
        return loadWord(output, llvm.address(output, reference, offset), false);
    }

    void storeObjectWord(StringBuilder output, String reference, int offset, String word) {
        storeWord(output, llvm.address(output, reference, offset), word, false);
    }

    /** {@code value instanceof T}: 0 for {@code null}, else whether the object's type id word is {@code T}'s. */
    void emitInstanceOf(StringBuilder output, IrInstruction.InstanceOf check) {
        String reference = llvm.load(output, check.value());
        String isNull = llvm.temporary();
        String nonNull = llvm.newLabel("instanceofNonNull");
        String done = llvm.newLabel("instanceofDone");
        String entry = llvm.newLabel("instanceofEntry");
        output.append("  br label %").append(entry).append('\n')
                .append(entry).append(":\n")
                .append("  ").append(isNull).append(" = icmp eq i32 ").append(reference).append(", 0\n")
                .append("  br i1 ").append(isNull).append(", label %").append(done).append(", label %")
                .append(nonNull).append('\n')
                .append(nonNull).append(":\n");
        String typeId = loadWord(output, llvm.address(output, reference, 0), false);
        String matches = llvm.temporary();
        String result = llvm.temporary();
        output.append("  ").append(matches).append(" = icmp eq i32 ").append(typeId).append(", ")
                .append(check.typeId()).append('\n')
                .append("  br label %").append(done).append('\n')
                .append(done).append(":\n")
                .append("  ").append(result).append(" = phi i1 [ false, %").append(entry).append(" ], [ ")
                .append(matches).append(", %").append(nonNull).append(" ]\n");
        llvm.store(output, llvm.cast(output, "zext", "i1", result, "i32"), check.target());
    }

    void emitLoadField(StringBuilder output, IrInstruction.LoadField load) {
        String address = llvm.address(output, llvm.load(output, load.receiver()), layout.fieldOffset(load.field()));
        llvm.storeAny(output, loadWord(output, address, load.target(), load.field().volatileField()), load.target());
    }

    void emitStoreField(StringBuilder output, IrInstruction.StoreField store) {
        String address = llvm.address(output, llvm.load(output, store.receiver()),
                layout.fieldOffset(store.field()));
        storeWord(output, address, store.value(), store.field().volatileField());
    }

    void emitLoadStatic(StringBuilder output, IrInstruction.LoadStatic load) {
        llvm.storeAny(output, loadWord(output, llvm.dataSymbol(layout.staticSymbol(load.field())), load.target(),
                load.field().volatileField()), load.target());
    }

    void emitStoreStatic(StringBuilder output, IrInstruction.StoreStatic store) {
        storeWord(output, llvm.dataSymbol(layout.staticSymbol(store.field())), store.value(),
                store.field().volatileField());
    }

    private String loadWord(StringBuilder output, String address, boolean volatileWord) {
        return load(output, address, "i32", volatileWord);
    }

    /** Loads the field at {@code address} as {@code target}'s slot type. */
    private String loadWord(StringBuilder output, String address, Value target, boolean volatileWord) {
        String wide = carrierAccess.loadWide(output, address, target);
        if (wide != null) {
            return wide;
        }
        carrierAccess.loadBarrier(output, volatileWord);
        String word = load(output, address, LlvmEmitter.slotType(target), volatileWord);
        carrierAccess.barrierAfter(output, volatileWord);
        return word;
    }

    private String load(StringBuilder output, String address, String type, boolean volatileWord) {
        String word = llvm.temporary();
        output.append("  ").append(word).append(" = load ").append(volatileWord ? "volatile " : "").append(type)
                .append(", ptr ").append(address).append(", align 4\n");
        return word;
    }

    /** Stores {@code value}, as its slot type, to the field at {@code address}. */
    private void storeWord(StringBuilder output, String address, Value value, boolean volatileWord) {
        String operand = llvm.loadAny(output, value);
        if (carrierAccess.storeWide(output, address, value, operand)) {
            return;
        }
        carrierAccess.barrier(output, volatileWord);
        output.append("  store ").append(volatileWord ? "volatile " : "").append(LlvmEmitter.slotType(value))
                .append(' ').append(operand).append(", ptr ").append(address).append(", align 4\n");
        carrierAccess.barrierAfter(output, volatileWord);
    }

    private void storeWord(StringBuilder output, String address, String word, boolean volatileWord) {
        output.append("  store ").append(volatileWord ? "volatile " : "").append("i32 ").append(word)
                .append(", ptr ").append(address).append(", align 4\n");
    }

    void emitIntArrayConst(StringBuilder output, IrInstruction.IntArrayConst array) {
        llvm.store(output, llvm.dataAddress(output, layout.intArraySymbol(array)), array.target());
    }

    void emitConstantTableRef(StringBuilder output, IrInstruction.ConstantTableRef table) {
        llvm.store(output, llvm.dataAddress(output, layout.constantTableSymbol(table.table().field())),
                table.target());
    }

    void emitNewArray(StringBuilder output, IrInstruction.NewArray newArray) {
        int elementSize = elementSize(newArray.elementType());
        String length = Integer.toString(newArray.length());
        String bytes = Integer.toString(LENGTH_BYTES + elementSize * newArray.length());
        llvm.store(output, allocateArray(output, bytes, length, elementSize), newArray.target());
    }

    void emitDynamicNewArray(StringBuilder output, IrInstruction.DynamicNewArray newArray) {
        int elementSize = elementSize(newArray.elementType());
        String length = llvm.load(output, newArray.length());
        String payload = llvm.temporary();
        String bytes = llvm.temporary();
        output.append("  ").append(payload).append(" = mul i32 ").append(length).append(", ").append(elementSize)
                .append('\n')
                .append("  ").append(bytes).append(" = add i32 ").append(payload).append(", ").append(LENGTH_BYTES)
                .append('\n');
        llvm.store(output, allocateArray(output, bytes, length, elementSize), newArray.target());
    }

    /**
     * {@code new T[d0][d1]...} with constant dimensions: the outer reference array first, stored to its target so the
     * collector reaches it, then every nested array depth-first, each stored into its parent (reloaded from the root
     * through the known indexes) right after its allocation, before the next allocation can collect.
     */
    void emitNewMultiArray(StringBuilder output, IrInstruction.NewMultiArray array) {
        int length = array.dimensions().getFirst();
        String outer = allocateArray(output, Integer.toString(LENGTH_BYTES + WORD * length), Integer.toString(length),
                WORD);
        llvm.store(output, outer, array.target());
        emitNestedArrays(output, array, List.of());
    }

    private void emitNestedArrays(StringBuilder output, IrInstruction.NewMultiArray array,
                                  List<Integer> parentIndexes) {
        int parentDimension = parentIndexes.size();
        if (parentDimension == array.dimensions().size() - 1) {
            return;
        }
        int childLength = array.dimensions().get(parentDimension + 1);
        int childElementSize = parentDimension + 1 == array.dimensions().size() - 1
                ? elementSize(array.leafType()) : WORD;
        for (int index = 0; index < array.dimensions().get(parentDimension); index++) {
            String child = allocateArray(output, Integer.toString(LENGTH_BYTES + childElementSize * childLength),
                    Integer.toString(childLength), childElementSize);
            String parent = llvm.load(output, array.target());
            for (int parentIndex : parentIndexes) {
                parent = loadWord(output, llvm.address(output, parent, parentIndex * WORD), false);
            }
            storeWord(output, llvm.address(output, parent, index * WORD), child, false);
            List<Integer> childIndexes = new ArrayList<>(parentIndexes);
            childIndexes.add(index);
            emitNestedArrays(output, array, List.copyOf(childIndexes));
        }
    }

    /** {@code juno_alloc}s an array, stores its length word and returns the address of its first element. */
    private String allocateArray(StringBuilder output, String bytes, String length, int elementSize) {
        String block = llvm.callWord(output, allocationFunction,
                List.of(bytes, Integer.toString(Math.min(elementSize, WORD))));
        storeWord(output, llvm.address(output, block, 0), length, false);
        String elements = llvm.temporary();
        output.append("  ").append(elements).append(" = add i32 ").append(block).append(", ").append(LENGTH_BYTES)
                .append('\n');
        return elements;
    }

    /** A pointer to element {@code index} of {@code array}. */
    private String elementAddress(StringBuilder output, Value array, Value index, ArrayElementType type) {
        String base = llvm.address(output, llvm.load(output, array), 0);
        String offset = llvm.load(output, index);
        String element = llvm.temporary();
        output.append("  ").append(element).append(" = getelementptr ").append(elementType(type)).append(", ptr ")
                .append(base).append(", i32 ").append(offset).append('\n');
        return element;
    }

    void emitArrayLoad(StringBuilder output, IrInstruction.ArrayLoad load) {
        String address = elementAddress(output, load.array(), load.index(), load.elementType());
        String type = elementType(load.elementType());
        String element = llvm.temporary();
        output.append("  ").append(element).append(" = load ").append(type).append(", ptr ").append(address)
                .append(", align ").append(alignment(load.elementType())).append('\n');
        String word = switch (load.elementType()) {
            case BYTE, SHORT -> extend(output, "sext", type, element);
            case CHAR -> extend(output, "zext", type, element);
            default -> element;
        };
        llvm.storeAny(output, word, load.target());
    }

    private String extend(StringBuilder output, String extension, String type, String value) {
        String result = llvm.temporary();
        output.append("  ").append(result).append(" = ").append(extension).append(' ').append(type).append(' ')
                .append(value).append(" to i32\n");
        return result;
    }

    void emitArrayStore(StringBuilder output, IrInstruction.ArrayStore store) {
        String address = elementAddress(output, store.array(), store.index(), store.elementType());
        String type = elementType(store.elementType());
        String value = llvm.loadAny(output, store.value());
        if (!type.equals("i32") && !type.equals("i64")) {
            String truncated = llvm.temporary();
            output.append("  ").append(truncated).append(" = trunc i32 ").append(value).append(" to ").append(type)
                    .append('\n');
            value = truncated;
        }
        output.append("  store ").append(type).append(' ').append(value).append(", ptr ").append(address)
                .append(", align ").append(alignment(store.elementType())).append('\n');
    }

    /** Panics unless {@code 0 <= index < length}: one unsigned comparison covers both ends. */
    void emitBoundsCheck(StringBuilder output, IrInstruction.BoundsCheck check) {
        panicUnlessBelow(output, llvm.load(output, check.index()), Integer.toString(check.length()));
    }

    /** Like {@link #emitBoundsCheck}, against the length word stored in front of the array's elements. */
    void emitArrayBoundsCheck(StringBuilder output, IrInstruction.ArrayBoundsCheck check) {
        String length = arrayLength(output, check.array());
        panicUnlessBelow(output, llvm.load(output, check.index()), length);
    }

    void emitArrayLength(StringBuilder output, IrInstruction.ArrayLength length) {
        llvm.store(output, arrayLength(output, length.array()), length.target());
    }

    private String arrayLength(StringBuilder output, Value array) {
        return loadWord(output, llvm.address(output, llvm.load(output, array), -LENGTH_BYTES), false);
    }

    private void panicUnlessBelow(StringBuilder output, String index, String length) {
        String inBounds = llvm.temporary();
        String ok = llvm.newLabel("boundsOk");
        String outOfBounds = llvm.newLabel("outOfBounds");
        output.append("  ").append(inBounds).append(" = icmp ult i32 ").append(index).append(", ").append(length)
                .append('\n')
                .append("  br i1 ").append(inBounds).append(", label %").append(ok).append(", label %")
                .append(outOfBounds).append('\n')
                .append(outOfBounds).append(":\n");
        llvm.callNoReturn(output, "juno_panic");
        output.append(ok).append(":\n");
    }

    /** Panics when {@code value} is {@code null}. */
    void emitNullCheck(StringBuilder output, IrInstruction.NullCheck check) {
        String reference = llvm.load(output, check.value());
        String isNull = llvm.temporary();
        String ok = llvm.newLabel("nonNull");
        String fails = llvm.newLabel("null");
        output.append("  ").append(isNull).append(" = icmp eq i32 ").append(reference).append(", 0\n")
                .append("  br i1 ").append(isNull).append(", label %").append(fails).append(", label %").append(ok)
                .append('\n')
                .append(fails).append(":\n");
        llvm.callNoReturn(output, "juno_panic");
        output.append(ok).append(":\n");
    }

    private String elementType(ArrayElementType type) {
        return switch (type) {
            case BYTE -> "i8";
            case CHAR, SHORT -> "i16";
            case INT, REFERENCE, FLOAT -> "i32";
            case LONG, DOUBLE -> "i64";
        };
    }

    /** An element's alignment: its size, but at most a word, since the arena aligns an array to a word. */
    private int alignment(ArrayElementType type) {
        return Math.min(elementSize(type), WORD);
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
