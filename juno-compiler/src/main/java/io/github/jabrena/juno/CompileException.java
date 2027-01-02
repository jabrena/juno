package io.github.jabrena.juno;

/**
 * A user-facing error produced while linking or compiling Java bytecode.
 *
 * @since 0.1.0
 */
public final class CompileException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public CompileException(String message) {
        super(message);
    }

    public CompileException(String message, Throwable cause) {
        super(message, cause);
    }
}
