package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

/** Looks for the logo among the icons. */
public interface Search {
    /** Runs the search and returns what it found. */
    SearchResult find();
}
