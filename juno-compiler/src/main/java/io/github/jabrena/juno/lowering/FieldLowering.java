package io.github.jabrena.juno.lowering;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.FieldInfo;
import io.github.jabrena.juno.classfile.FieldRef;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.intrinsic.Intrinsic;
import io.github.jabrena.juno.ir.ArrayElementType;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.JunoType;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.AtomicSupport;
import io.github.jabrena.juno.linker.BigNumberSupport;
import io.github.jabrena.juno.linker.BoardJdkClasses;
import io.github.jabrena.juno.linker.ClojureSupport;
import io.github.jabrena.juno.linker.ConcurrencySupport;
import io.github.jabrena.juno.linker.ConstantTables;
import io.github.jabrena.juno.linker.DatagramSupport;
import io.github.jabrena.juno.linker.Descriptor;
import io.github.jabrena.juno.linker.LocalDateTimeSupport;
import io.github.jabrena.juno.linker.LockSupport;
import io.github.jabrena.juno.linker.ScopedValueSupport;
import io.github.jabrena.juno.linker.SocketSupport;
import io.github.jabrena.juno.linker.ThreadSupport;
import io.github.jabrena.juno.linker.UuidSupport;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static io.github.jabrena.juno.bytecode.Opcodes.GETFIELD;
import static io.github.jabrena.juno.bytecode.Opcodes.GETSTATIC;
import static io.github.jabrena.juno.bytecode.Opcodes.PUTFIELD;
import static io.github.jabrena.juno.bytecode.Opcodes.PUTSTATIC;

/**
 * {@code getstatic}/{@code putstatic}/{@code getfield}/{@code putfield}. A static read may resolve at compile time
 * instead: to a flash table, a {@code BigInteger}/{@code BigDecimal} constant, an enum ordinal or an enum switch map.
 *
 * @since 0.1.0
 */
final class FieldLowering implements InstructionLowering {
    private final ThreadSupport threadSupport = new ThreadSupport();

    private final AtomicSupport atomicSupport = new AtomicSupport();
    private final ConcurrencySupport concurrencySupport = new ConcurrencySupport();

    private final LockSupport lockSupport = new LockSupport();

    private final ScopedValueSupport scopedValueSupport = new ScopedValueSupport();

    private final BigNumberSupport bigNumberSupport = new BigNumberSupport();

    private final UuidSupport uuidSupport = new UuidSupport();
    private final DatagramSupport datagramSupport = new DatagramSupport();
    private final SocketSupport socketSupport = new SocketSupport();

    private final LocalDateTimeSupport localDateTimeSupport = new LocalDateTimeSupport();

    private final MethodContext context;
    private final OperandStack stack;
    private final FreshValues values;
    private final EnumResolver enums;
    private final EnumStaticFieldGuard enumStatics;

    FieldLowering(MethodContext context) {
        this.context = context;
        this.stack = context.stack();
        this.values = context.values();
        this.enums = new EnumResolver(context.classes(), context.program().decoder());
        this.enumStatics = new EnumStaticFieldGuard(context.classes(), context.program().decoder());
    }

    @Override
    public void lower(Instruction instruction) {
        FieldRef field = context.constantPool().fieldRef(instruction.operandA());
        switch (instruction.opcode()) {
            case GETSTATIC -> getStatic(instruction, field);
            case PUTSTATIC -> {
                Value value = stack.pop(staticFieldType(instruction, field));
                context.emit(new IrInstruction.StoreStatic(declaredField(field), value));
            }
            case GETFIELD -> getField(instruction, field);
            case PUTFIELD -> {
                Value value = stack.pop(instanceFieldType(instruction, field));
                Value receiver = stack.pop();
                context.emit(new IrInstruction.StoreField(declaredField(field), receiver, value));
            }
            default -> throw new IllegalStateException("Not a field opcode: " + instruction.opcode());
        }
    }

    private void getStatic(Instruction instruction, FieldRef field) {
        Integer ordinal = enums.ordinal(field);
        Optional<BigNumberSupport.Constant> bigConstant = bigNumberSupport.constant(field);
        ConstantTables.Table table = context.program().constantTables().table(field);
        if (table != null) {
            Value target = values.int32();
            context.emit(new IrInstruction.ConstantTableRef(target, table));
            context.facts().markKnownArray(target, table.length());
            stack.push(target);
        } else if (bigConstant.isPresent()) {
            pushBigConstant(bigConstant.get());
        } else if (localDateTimeSupport.isMinimum(field)) {
            Value handle = values.int32();
            context.emit(new IrInstruction.IntrinsicCall(Optional.of(handle),
                    io.github.jabrena.juno.intrinsic.Intrinsic.LOCAL_DATE_TIME_MIN,
                    Optional.empty(), List.of(), List.of()));
            stack.push(handle);
        } else if (clojureConstant(field).isPresent()) {
            stack.pushInt((int) clojureConstant(field).getAsLong());
        } else if (ordinal != null) {
            stack.pushInt(ordinal);
        } else if (field.name().startsWith("$SwitchMap$")) {
            List<Integer> mapping = enums.switchMap(field);
            Value target = values.int32();
            context.emit(new IrInstruction.IntArrayConst(target, mapping));
            context.facts().markKnownArray(target, mapping.size());
            stack.push(target);
        } else {
            enumStatics.requireNoInitializerOnlyStatic(field);
            Value target = values.of(staticFieldType(instruction, field));
            context.emit(new IrInstruction.LoadStatic(target, declaredField(field)));
            stack.push(target);
        }
    }

    /** The int literal a Clojure class sets this static field to, read at link-free compile time (see ClojureSupport). */
    private OptionalLong clojureConstant(FieldRef field) {
        JavaClass owner = context.classes().get(field.owner());
        return owner == null ? OptionalLong.empty()
                : ClojureSupport.constantStaticField(owner, field.name(), context.program().decoder());
    }

    private void pushBigConstant(BigNumberSupport.Constant constant) {
        Optional<Intrinsic> intrinsic = constant.intrinsic();
        if (intrinsic.isEmpty()) {
            stack.pushInt(constant.value());
            return;
        }
        Value which = values.int32();
        context.emit(new IrInstruction.Const(which, constant.value()));
        Value handle = values.int32();
        context.emit(new IrInstruction.IntrinsicCall(Optional.of(handle), intrinsic.get(),
                Optional.empty(), List.of(which), List.of()));
        stack.push(handle);
    }

    /** An enum's integer field reads from a per-ordinal table, since the "object" is just its ordinal. */
    private void getField(Instruction instruction, FieldRef field) {
        JunoType type = instanceFieldType(instruction, field);
        Value receiver = stack.pop();
        Value target = values.of(type);
        List<Integer> enumFieldValues = enums.integerFieldValues(field);
        if (enumFieldValues != null) {
            Value table = values.int32();
            context.emit(new IrInstruction.IntArrayConst(table, enumFieldValues));
            context.emit(new IrInstruction.BoundsCheck(receiver, enumFieldValues.size()));
            context.emit(new IrInstruction.ArrayLoad(target, ArrayElementType.INT, table, receiver));
        } else {
            context.emit(new IrInstruction.LoadField(target, declaredField(field), receiver));
        }
        stack.push(target);
    }

    private JunoType staticFieldType(Instruction instruction, FieldRef field) {
        FieldInfo declaration = declaration(field);
        if (declaration == null || !declaration.isStatic()) {
            throw new CompileException(context.at(instruction) + ": static field not found: " + field.displayName());
        }
        return typeOf(instruction, field);
    }

    private JunoType instanceFieldType(Instruction instruction, FieldRef field) {
        FieldInfo declaration = declaration(field);
        if (declaration == null || declaration.isStatic()) {
            throw new CompileException(context.at(instruction) + ": instance field not found: "
                    + field.displayName());
        }
        return typeOf(instruction, field);
    }

    private @Nullable FieldInfo declaration(FieldRef field) {
        JavaClass owner = context.classes().get(field.owner());
        while (owner != null) {
            FieldInfo declaration = owner.findField(field.name(), field.descriptor());
            if (declaration != null) {
                return declaration;
            }
            owner = owner.superClassName() == null ? null : context.classes().get(owner.superClassName());
        }
        return null;
    }

    /** Canonicalizes an inherited field reference so every class uses the declaring class's storage slot. */
    private FieldRef declaredField(FieldRef field) {
        JavaClass owner = context.classes().get(field.owner());
        while (owner != null) {
            FieldInfo declaration = owner.findField(field.name(), field.descriptor());
            if (declaration != null) {
                return new FieldRef(owner.name(), field.name(), field.descriptor(), declaration.isVolatile());
            }
            owner = owner.superClassName() == null ? null : context.classes().get(owner.superClassName());
        }
        return field;
    }

    /** Every reference Juno supports (strings, arrays, handles, program objects) is a 32-bit word. */
    private JunoType typeOf(Instruction instruction, FieldRef field) {
        String descriptor = field.descriptor();
        if (Descriptor.isIntegerLike(descriptor)) {
            return JunoType.INT32;
        }
        if (Descriptor.isLong(descriptor)) {
            return JunoType.INT64;
        }
        if (Descriptor.isFloat(descriptor)) {
            return JunoType.FLOAT32;
        }
        if (Descriptor.isDouble(descriptor)) {
            return JunoType.FLOAT64;
        }
        if (Descriptor.isString(descriptor)
                || threadSupport.isThreadType(descriptor)
                || scopedValueSupport.isScopedValueType(descriptor)
                || bigNumberSupport.isBigNumberType(descriptor)
                || uuidSupport.isUuidType(descriptor)
                || datagramSupport.isDatagramType(descriptor)
                || socketSupport.isSocketType(descriptor)
                || localDateTimeSupport.isLocalDateTimeType(descriptor)
                || lockSupport.isReentrantLockType(descriptor)
                || atomicSupport.isAtomicType(descriptor)
                || concurrencySupport.isConcurrencyType(descriptor)
                || ClojureSupport.isHandleType(descriptor)
                || Descriptor.isArrayType(descriptor)
                || Descriptor.isReferenceType(descriptor, context.classes().keySet())) {
            return JunoType.INT32;
        }
        JavaClass owner = context.classes().get(field.owner());
        if (owner != null && (ClojureSupport.isClojureObjectField(owner, descriptor)
                || BoardJdkClasses.isObjectField(owner, descriptor))) {
            return JunoType.INT32;
        }
        throw new CompileException(context.at(instruction) + ": unsupported field type: " + field.displayName());
    }
}
