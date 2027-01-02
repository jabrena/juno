package io.github.jabrena.juno.classfile;

/**
 * A resolved {@code CONSTANT_MethodHandle} whose target is an instance field.
 *
 * @since 0.1.0
 */
public record FieldHandleRef(int referenceKind, FieldRef field) {
    public static final int REF_GET_FIELD = 1;
}
