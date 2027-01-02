package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

/**
 * Looks for the logo among the icons.
 *
 * @since 0.3.0
 */
public interface Search {
    /** Runs the search and returns what it found. */
    SearchResult find();
}
