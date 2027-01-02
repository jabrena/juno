package io.github.jabrena.juno.ir;

import io.github.jabrena.juno.classfile.MethodRef;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The order the program's {@code <clinit>} methods run at startup. A JVM initializes a class on its first active use
 * ({@code getstatic}, {@code putstatic}, {@code invokestatic}, {@code new}), so a class's initializer never sees
 * another class's statics before they are set. Juno runs every initializer once before {@code main}, so it orders
 * them the same way: each initializer runs after the initializers of every class it touches, directly or through the
 * methods it calls (never through another {@code <clinit>}). Classes that touch each other, and classes with no
 * dependency between them, keep the order the program lists their initializers in.
 *
 * @since 0.3.0
 */
final class StaticInitializerOrder {
    private static final String INITIALIZER = "<clinit>";

    private final Map<MethodRef, IrMethod> byReference = new HashMap<>();
    private final Map<String, MethodRef> initializerOf = new LinkedHashMap<>();

    StaticInitializerOrder(List<IrMethod> methods) {
        for (IrMethod method : methods) {
            byReference.put(method.reference(), method);
            if (method.reference().name().equals(INITIALIZER)) {
                initializerOf.put(method.reference().owner(), method.reference());
            }
        }
    }

    /** The initializers in the order they must run. */
    List<MethodRef> order() {
        List<String> classes = new ArrayList<>(initializerOf.keySet());
        Map<String, Set<String>> dependencies = new HashMap<>();
        for (String owner : classes) {
            dependencies.put(owner, touchedClasses(Objects.requireNonNull(initializerOf.get(owner))));
        }
        List<MethodRef> ordered = new ArrayList<>(classes.size());
        Set<String> done = new HashSet<>();
        while (ordered.size() < classes.size()) {
            String next = firstReady(classes, dependencies, done);
            done.add(next);
            ordered.add(Objects.requireNonNull(initializerOf.get(next)));
        }
        return List.copyOf(ordered);
    }

    /**
     * The first class, in program order, whose dependencies have all run; when only cycles remain, the first class
     * left, so a cycle keeps program order.
     */
    private String firstReady(List<String> classes, Map<String, Set<String>> dependencies, Set<String> done) {
        List<String> left = classes.stream().filter(owner -> !done.contains(owner)).toList();
        for (String owner : left) {
            if (done.containsAll(Objects.requireNonNull(dependencies.get(owner)))) {
                return owner;
            }
        }
        return left.getFirst();
    }

    /** The other classes with an initializer that {@code initializer} touches, through every method it reaches. */
    private Set<String> touchedClasses(MethodRef initializer) {
        Set<String> touched = new LinkedHashSet<>();
        Set<MethodRef> visited = new HashSet<>();
        Deque<MethodRef> pending = new ArrayDeque<>();
        pending.add(initializer);
        while (!pending.isEmpty()) {
            MethodRef current = pending.removeFirst();
            IrMethod method = byReference.get(current);
            if (method == null || !visited.add(current)) {
                continue;
            }
            for (IrBasicBlock block : method.blocks()) {
                for (IrInstruction instruction : block.instructions()) {
                    visit(instruction, touched, pending);
                }
            }
        }
        touched.remove(initializer.owner());
        touched.retainAll(initializerOf.keySet());
        return touched;
    }

    private void visit(IrInstruction instruction, Set<String> touched, Deque<MethodRef> pending) {
        switch (instruction) {
            case IrInstruction.LoadStatic load -> touched.add(load.field().owner());
            case IrInstruction.StoreStatic store -> touched.add(store.field().owner());
            case IrInstruction.NewObject object -> touched.add(object.className());
            case IrInstruction.Call call -> follow(call.method(), touched, pending);
            case IrInstruction.InterfaceCall call -> {
                for (InterfaceTarget target : call.targets()) {
                    follow(target.method(), touched, pending);
                }
            }
            case IrInstruction.LambdaCall call -> follow(call.site().implementation().method(), touched, pending);
            default -> {
            }
        }
    }

    /** A call touches its target's class and everything the target touches; another initializer is not entered. */
    private void follow(MethodRef target, Set<String> touched, Deque<MethodRef> pending) {
        touched.add(target.owner());
        if (!target.name().equals(INITIALIZER)) {
            pending.add(target);
        }
    }
}
