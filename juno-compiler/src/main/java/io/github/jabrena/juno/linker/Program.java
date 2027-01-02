package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.HttpReachability;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.classfile.JavaClass;
import io.github.jabrena.juno.classfile.MethodRef;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@code classes} is every class loaded from the classpath (not just reachable methods' owners) — needed so
 * that lowering can resolve a {@code getstatic} on an enum constant field to its ordinal, since the field's
 * owner class may differ from the reachable method's own owner and is otherwise never visited (its
 * {@code <clinit>}/{@code <init>}/{@code values()}/etc. are deliberately never added to {@code methods}).
 *
 * <p>{@code board} is the single board this build targets, resolved from the entry point's {@code @Board}
 * annotation (or the explicitly requested board when absent) and, when it declares more than one board, the requested
 * board passed to {@link Linker#link(java.util.Map, String, java.util.Optional)}. {@code watchdogTimeoutMillis}
 * is the entry point's {@code @Watchdog} annotation's {@code timeoutMillis} value, or empty when the entry
 * point has no {@code @Watchdog} annotation.
 *
 * <p>{@code clojureFunctions} lists the {@code invokeStatic(ISeq)} of each Clojure function a namespace interns, in
 * the order the linker found them. A Clojure var's handle is its function's position in this list plus one.
 *
 * @since 0.1.0
 */
public record Program(MethodRef entryPoint, List<LinkedMethod> methods, Map<String, JavaClass> classes,
                       Board board, Optional<Integer> watchdogTimeoutMillis,
                       Map<InterfaceCallSite, InterfaceDispatch> interfaceDispatches,
                       Map<LambdaCallSite, LambdaSite> lambdaSites, List<MethodRef> clojureFunctions,
                       HttpReachability httpReachability) {
    public Program {
        interfaceDispatches = Map.copyOf(interfaceDispatches);
        lambdaSites = Map.copyOf(lambdaSites);
        clojureFunctions = List.copyOf(clojureFunctions);
    }
}
