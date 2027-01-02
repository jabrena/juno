package io.github.jabrena.juno.classfile;

/**
 * A resolved CONSTANT_InvokeDynamic call-site name/type plus its bootstrap-table index.
 *
 * @since 0.1.0
 */
public record InvokeDynamicRef(int bootstrapMethodIndex, String name, String descriptor) {
}
