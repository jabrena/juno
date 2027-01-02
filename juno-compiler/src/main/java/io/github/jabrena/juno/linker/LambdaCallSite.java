package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.classfile.MethodRef;

/**
 * Identity of one {@code invokedynamic} lambda factory in a reachable method.
 *
 * @since 0.1.0
 */
public record LambdaCallSite(MethodRef caller, int bytecodeOffset) {
}
