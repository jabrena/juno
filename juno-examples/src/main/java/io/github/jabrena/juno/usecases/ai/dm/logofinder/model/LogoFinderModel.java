package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.hardware.time.Clock;

import java.util.concurrent.ExecutionException;

/** The logo-finder model: runs the decision-model search and records its timing. */
public final class LogoFinderModel {
    private static final int RUNS = 5;

    private final LogoSearch search;
    private final Clock clock;
    private SearchResult result = new NoLogoFound();
    private int micros;

    public LogoFinderModel(IconCatalog catalog, DecisionModel decisionModel, Clock clock) {
        this.search = new LogoSearch(catalog, decisionModel);
        this.clock = clock;
    }

    public SearchResult find() throws InterruptedException, ExecutionException {
        int start = clock.micros();
        for (int run = 0; run < RUNS; run++) {
            result = search.parallel();
        }
        micros = (clock.micros() - start) / RUNS;
        return result;
    }

    public int micros() {
        return micros;
    }

    public int matches(SearchResult result) {
        return search.matches(result);
    }

    public static int iconOf(SearchResult result) {
        return result instanceof Found found ? found.icon() : -1;
    }
}
