package io.github.jabrena.juno.analysis;

import java.util.List;

/**
 * Where control flow goes after the last instruction of a {@link BasicBlock}.
 *
 * @since 0.1.0
 */
public sealed interface Terminator {
    /** Unconditional {@code goto}. */
    record Jump(int target) implements Terminator {}

    /** A conditional branch: control goes to {@code trueTarget} or falls through to {@code falseTarget}. */
    record Branch(int trueTarget, int falseTarget) implements Terminator {}

    /** A supported JVM return opcode, or the implicit return past the last instruction of a method. */
    record Return() implements Terminator {}

    /**
     * {@code athrow}: control continues at one of {@code handlers} — the distinct handler offsets whose
     * exception-table ranges cover the throw, in matching order — or leaves the method when none catches it.
     */
    record Throw(List<Integer> handlers) implements Terminator {
        public Throw {
            handlers = List.copyOf(handlers);
        }
    }

    /** Falls into the next block without an explicit branch instruction. */
    record Fallthrough(int target) implements Terminator {}

    record Switch(List<Integer> keys, List<Integer> targets, int defaultTarget) implements Terminator {
        public Switch {
            keys = List.copyOf(keys);
            targets = List.copyOf(targets);
        }
    }
}
