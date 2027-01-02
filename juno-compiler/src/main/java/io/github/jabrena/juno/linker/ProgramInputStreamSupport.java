package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.ConstantPool;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.SocketMethods;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.jabrena.juno.bytecode.Opcodes.INVOKESPECIAL;
import static io.github.jabrena.juno.bytecode.Opcodes.INVOKESTATIC;
import static io.github.jabrena.juno.bytecode.Opcodes.INVOKEVIRTUAL;

/**
 * Links a program's own {@code java.io.InputStream} classes. Every {@code InputStream} call is an intrinsic on a runtime
 * handle (an SD card file, a socket, an HTTP body), so a program's object would be taken for a handle. In a program that
 * creates such an object:
 *
 * <ul>
 *   <li>its class extends {@code juno-api}'s {@code ProgramInputStream}, which has the bodies {@code InputStream}'s
 *       methods have on the JVM, and its {@code super} calls go there;</li>
 *   <li>each {@code invokevirtual} of {@code InputStream}, and of {@code Properties.load}, becomes an
 *       {@code invokestatic} of the {@code ProgramInputStreams} method that tells an object from a handle. The operands
 *       are the same, so no instruction moves.</li>
 * </ul>
 *
 * <p>Any other program is linked exactly as it was read.
 *
 * @since 0.3.0
 */
final class ProgramInputStreamSupport {
    private static final String INPUT_STREAM = SocketMethods.INPUT_STREAM;
    private static final String PROGRAM_STREAM = "io/github/jabrena/juno/hardware/internal/ProgramInputStream";
    private static final String BRIDGE = "io/github/jabrena/juno/hardware/internal/ProgramInputStreams";
    /** The packages of the board-side streams, whose objects the runtime itself reads. */
    private static final List<String> BOARD_JDK_PREFIXES = List.of("java/", "javax/", "com/sun/");

    private static final Map<MethodRef, MethodRef> BRIDGED = Map.of(
            new MethodRef(INPUT_STREAM, "read", "()I"),
            new MethodRef(BRIDGE, "read", "(Ljava/io/InputStream;)I"),
            new MethodRef(INPUT_STREAM, "read", "([BII)I"),
            new MethodRef(BRIDGE, "read", "(Ljava/io/InputStream;[BII)I"),
            new MethodRef(INPUT_STREAM, "available", "()I"),
            new MethodRef(BRIDGE, "available", "(Ljava/io/InputStream;)I"),
            new MethodRef(INPUT_STREAM, "close", "()V"),
            new MethodRef(BRIDGE, "close", "(Ljava/io/InputStream;)V"),
            new MethodRef("java/util/Properties", "load", "(Ljava/io/InputStream;)V"),
            new MethodRef(BRIDGE, "load", "(Ljava/util/Properties;Ljava/io/InputStream;)V"));

    /** {@code classes} with each stream class of the program's own on {@code ProgramInputStream}. */
    Map<String, JavaClass> withProgramStreams(Map<String, JavaClass> classes) {
        if (!classes.containsKey(PROGRAM_STREAM) || classes.values().stream().noneMatch(this::isProgramStream)) {
            return classes;
        }
        Map<String, JavaClass> result = new LinkedHashMap<>(classes);
        result.replaceAll((_, type) -> isProgramStream(type) ? type.withSuperClass(PROGRAM_STREAM,
                type.constantPool().withMethods(superMethods(type.constantPool()))) : type);
        return result;
    }

    /** Whether the program creates an object of a stream class of its own. */
    boolean createsProgramStream(Program program) {
        return program.methods().stream().filter(linked -> linked.method().name().equals("<init>"))
                .anyMatch(linked -> extendsProgramStream(linked.owner(), program.classes()));
    }

    /** {@code classes} with the bridge methods added to the constant pool of each class that calls a bridged one. */
    Map<String, JavaClass> withBridgedCalls(Map<String, JavaClass> classes) {
        Map<String, JavaClass> result = new LinkedHashMap<>(classes);
        result.replaceAll((name, type) -> name.equals(BRIDGE) ? type
                : type.withConstantPool(type.constantPool().withMethods(bridgeMethods(type.constantPool()))));
        return result;
    }

    /** The method's instructions with their calls redirected, as far as {@code owner}'s constant pool was prepared. */
    List<Instruction> redirect(List<Instruction> instructions, JavaClass owner) {
        ConstantPool pool = owner.constantPool();
        if (pool.addedMethods().isEmpty()) {
            return instructions;
        }
        return instructions.stream().map(instruction -> redirect(instruction, pool)).toList();
    }

    /** Whether {@code method} is one of the bridge's, which may take the {@code Properties} a program's own may not. */
    boolean isBridge(MethodRef method) {
        return BRIDGED.containsValue(method);
    }

    private Instruction redirect(Instruction instruction, ConstantPool pool) {
        if (instruction.opcode() == INVOKEVIRTUAL) {
            MethodRef bridge = BRIDGED.get(pool.methodRef(instruction.operandA()));
            return bridge == null ? instruction : call(instruction, INVOKESTATIC, bridge, pool);
        }
        if (instruction.opcode() == INVOKESPECIAL) {
            MethodRef called = pool.methodRef(instruction.operandA());
            return called.owner().equals(INPUT_STREAM)
                    ? call(instruction, INVOKESPECIAL, onProgramStream(called), pool) : instruction;
        }
        return instruction;
    }

    /** {@code instruction} calling {@code method}, or unchanged when the pool was not given it. */
    private Instruction call(Instruction instruction, int opcode, MethodRef method, ConstantPool pool) {
        Integer index = pool.addedMethods().get(method);
        return index == null ? instruction
                : new Instruction(instruction.offset(), opcode, index, instruction.operandB());
    }

    private List<MethodRef> superMethods(ConstantPool pool) {
        return pool.methodRefs().stream().filter(method -> method.owner().equals(INPUT_STREAM))
                .map(this::onProgramStream).toList();
    }

    private List<MethodRef> bridgeMethods(ConstantPool pool) {
        List<MethodRef> bridges = new ArrayList<>();
        for (MethodRef method : pool.methodRefs()) {
            MethodRef bridge = BRIDGED.get(method);
            if (bridge != null) {
                bridges.add(bridge);
            }
        }
        return bridges;
    }

    private MethodRef onProgramStream(MethodRef method) {
        return new MethodRef(PROGRAM_STREAM, method.name(), method.descriptor());
    }

    private boolean isProgramStream(JavaClass type) {
        return INPUT_STREAM.equals(type.superClassName()) && !type.name().equals(PROGRAM_STREAM)
                && BOARD_JDK_PREFIXES.stream().noneMatch(type.name()::startsWith);
    }

    private boolean extendsProgramStream(JavaClass type, Map<String, JavaClass> classes) {
        for (JavaClass current = type; current != null && current.superClassName() != null;
                current = classes.get(current.superClassName())) {
            if (current.superClassName().equals(PROGRAM_STREAM)) {
                return true;
            }
        }
        return false;
    }
}
