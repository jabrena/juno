package io.github.jabrena.juno.dm;

/** Thrown when a JDM1 model or inference request violates its declared shape. */
public final class JdmModelException extends IllegalArgumentException {
    public JdmModelException(String message) {
        super(message);
    }
}
