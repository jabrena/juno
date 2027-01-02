package io.github.jabrena.juno.ir;

import io.github.jabrena.juno.classfile.MethodRef;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@code throwableClasses} lists every exception class the program allocates; a class's index is the
 * id stored in each of its objects' headers (see {@code ThrowableTypes}). {@code objectTypeIds} assigns
 * deterministic non-zero ids only to concrete classes participating in polymorphic dispatch.
 *
 * @since 0.1.0
 */
public record IrProgram(MethodRef entryPoint, List<IrMethod> methods, Optional<Integer> watchdogTimeoutMillis,
                        List<String> throwableClasses, Map<String, Integer> objectTypeIds,
                        Map<String, String> superClasses) {
    public IrProgram {
        methods = List.copyOf(methods);
        throwableClasses = List.copyOf(throwableClasses);
        objectTypeIds = Map.copyOf(objectTypeIds);
        superClasses = Map.copyOf(superClasses);
    }

    public IrProgram(MethodRef entryPoint, List<IrMethod> methods, Optional<Integer> watchdogTimeoutMillis) {
        this(entryPoint, methods, watchdogTimeoutMillis, List.of(), Map.of());
    }

    public IrProgram(MethodRef entryPoint, List<IrMethod> methods, Optional<Integer> watchdogTimeoutMillis,
                     List<String> throwableClasses) {
        this(entryPoint, methods, watchdogTimeoutMillis, throwableClasses, Map.of());
    }

    public IrProgram(MethodRef entryPoint, List<IrMethod> methods, Optional<Integer> watchdogTimeoutMillis,
                     List<String> throwableClasses, Map<String, Integer> objectTypeIds) {
        this(entryPoint, methods, watchdogTimeoutMillis, throwableClasses, objectTypeIds, Map.of());
    }

    public IrProgram(MethodRef entryPoint, List<IrMethod> methods) {
        this(entryPoint, methods, Optional.empty());
    }

    /**
     * The {@code <clinit>} methods in the order they run before {@code main}: every class's initializer after the
     * initializers of the classes it touches, as a JVM's first-use initialization orders them.
     */
    public List<MethodRef> staticInitializerOrder() {
        return new StaticInitializerOrder(methods).order();
    }

    /** This program with its methods replaced, as an optimization pass produces it. */
    public IrProgram withMethods(List<IrMethod> replacement) {
        return new IrProgram(entryPoint, replacement, watchdogTimeoutMillis, throwableClasses, objectTypeIds,
                superClasses);
    }
}
