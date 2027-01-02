package io.github.jabrena.juno.dm;

/**
 * Thrown when a JDM1 model or inference request violates its declared shape.
 *
 * @since 0.3.0
 */
public final class JdmModelException extends IllegalArgumentException {
    public JdmModelException(String message) {
        super(message);
    }
}
