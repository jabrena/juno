package io.github.jabrena.juno.ir;

import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.linker.LambdaSite;
import org.jspecify.annotations.Nullable;

/**
 * One object type-id branch and its concrete method in a closed-world dispatch.
 *
 * @since 0.1.0
 */
public record InterfaceTarget(int typeId, MethodRef method, @Nullable LambdaSite lambda) {
    public InterfaceTarget(int typeId, MethodRef method) {
        this(typeId, method, null);
    }

    public boolean isLambda() {
        return lambda != null;
    }
}
