package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import io.github.jabrena.juno.ai.DecisionModel;

import java.util.concurrent.ExecutionException;

/** The logo-finder model: runs the decision-model search over the icons. */
public final class LogoFinderModel implements Search {
    private final LogoSearch search;

    public LogoFinderModel(IconCatalog catalog, DecisionModel decisionModel) {
        this.search = new LogoSearch(catalog, decisionModel);
    }

    /** Searches once and returns what it found. */
    @Override
    public SearchResult find() {
        try {
            return search.parallel();
        } catch (InterruptedException | ExecutionException failed) {
            // Nothing interrupts the board's main thread, and a subtask that fails reports no logo.
            return new NoLogoFound();
        }
    }
}
