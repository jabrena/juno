package io.github.jabrena.juno.lowering;

/**
 * A family of related opcodes and how to lower each of them.
 *
 * @since 0.1.0
 */
interface OpcodeGroup {
    void registerOn(OpcodeTable table);
}
