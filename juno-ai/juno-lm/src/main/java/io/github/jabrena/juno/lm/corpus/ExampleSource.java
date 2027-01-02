package io.github.jabrena.juno.lm.corpus;

/**
 * An endless stream of training examples.
 *
 * @since 0.1.0
 */
@FunctionalInterface
public interface ExampleSource {
    Example next();
}
