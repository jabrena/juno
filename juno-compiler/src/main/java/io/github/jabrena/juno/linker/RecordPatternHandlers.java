package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.ExceptionHandler;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.classfile.JavaMethod;
import io.github.jabrena.juno.classfile.MethodRef;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

import static io.github.jabrena.juno.bytecode.Opcodes.ALOAD_0;
import static io.github.jabrena.juno.bytecode.Opcodes.ARETURN;
import static io.github.jabrena.juno.bytecode.Opcodes.ATHROW;
import static io.github.jabrena.juno.bytecode.Opcodes.GETFIELD;
import static io.github.jabrena.juno.bytecode.Opcodes.INVOKEVIRTUAL;
import static io.github.jabrena.juno.bytecode.Opcodes.IRETURN;
import static io.github.jabrena.juno.bytecode.Opcodes.NEW;

/**
 * Drops the {@code MatchException} handlers javac wraps around the accessor calls of a record pattern, when those
 * accessors cannot throw.
 *
 * <p>For {@code o instanceof Found(int icon)} (and the same pattern in a {@code switch}) javac calls each component
 * accessor inside a try range that catches {@code Throwable} and rethrows it as a {@code MatchException}. The board has
 * neither class, so the handler alone would fail the link. A record's generated accessor, {@code aload_0; getfield;
 * return}, cannot throw, so for one the handler is dead: the entry is removed and the handler's block, which nothing
 * else reaches, is pruned with it. A handler is kept when any instruction in its range is something else, such as an
 * accessor the record declares itself, which may throw.
 *
 * @since 0.3.0
 */
final class RecordPatternHandlers {
    private static final String THROWABLE = "java/lang/Throwable";
    private static final String MATCH_EXCEPTION = "java/lang/MatchException";
    private static final int ACCESSOR_LENGTH = 5;

    private final Map<String, JavaClass> classes;

    RecordPatternHandlers(Map<String, JavaClass> classes) {
        this.classes = classes;
    }

    /** {@code method} without its dead record-pattern handlers, or {@code method} itself when it has none. */
    JavaMethod strip(JavaMethod method, List<Instruction> instructions, JavaClass owner) {
        List<ExceptionHandler> kept = method.exceptionHandlers().stream()
                .filter(handler -> !isDeadRecordPatternHandler(handler, instructions, owner))
                .toList();
        if (kept.size() == method.exceptionHandlers().size()) {
            return method;
        }
        return new JavaMethod(method.owner(), method.accessFlags(), method.name(), method.descriptor(),
                method.maxStack(), method.maxLocals(), method.code(), kept);
    }

    private boolean isDeadRecordPatternHandler(ExceptionHandler handler, List<Instruction> instructions,
            JavaClass owner) {
        if (!THROWABLE.equals(handler.catchType()) || !raisesMatchException(handler, instructions, owner)) {
            return false;
        }
        boolean covered = false;
        for (Instruction instruction : instructions) {
            if (!handler.covers(instruction.offset())) {
                continue;
            }
            if (!isPlainRecordAccessorCall(instruction, owner)) {
                return false;
            }
            covered = true;
        }
        return covered;
    }

    /** Whether {@code handler}'s block, from its first instruction to its {@code athrow}, creates a {@code MatchException}. */
    private static boolean raisesMatchException(ExceptionHandler handler, List<Instruction> instructions,
            JavaClass owner) {
        for (Instruction instruction : instructions) {
            if (instruction.offset() < handler.handlerPc()) {
                continue;
            }
            if (instruction.opcode() == NEW
                    && MATCH_EXCEPTION.equals(owner.constantPool().className(instruction.operandA()))) {
                return true;
            }
            if (instruction.opcode() == ATHROW) {
                return false;
            }
        }
        return false;
    }

    private boolean isPlainRecordAccessorCall(Instruction instruction, JavaClass owner) {
        if (instruction.opcode() != INVOKEVIRTUAL) {
            return false;
        }
        MethodRef called = owner.constantPool().methodRef(instruction.operandA());
        JavaClass record = classes.get(called.owner());
        if (record == null || !record.isRecord() || !called.descriptor().startsWith("()")) {
            return false;
        }
        JavaMethod accessor = record.findMethod(called.name(), called.descriptor());
        return accessor != null && isFieldRead(accessor.code());
    }

    /** {@code aload_0; getfield #n; xreturn}: the accessor javac generates, which cannot throw. */
    private static boolean isFieldRead(byte @Nullable [] code) {
        if (code == null || code.length != ACCESSOR_LENGTH) {
            return false;
        }
        int last = code[ACCESSOR_LENGTH - 1] & 0xFF;
        return (code[0] & 0xFF) == ALOAD_0 && (code[1] & 0xFF) == GETFIELD && last >= IRETURN && last <= ARETURN;
    }
}
