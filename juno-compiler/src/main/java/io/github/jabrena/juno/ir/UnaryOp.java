package io.github.jabrena.juno.ir;

/**
 * A single-operand operation: arithmetic negation or a narrowing conversion.
 *
 * @since 0.1.0
 */
public enum UnaryOp {
    NEGATE,
    TO_BYTE,
    TO_CHAR,
    TO_SHORT
}
