package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.ai.DecisionModel;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

/**
 * Asks the JEV model, icon by icon, "logo or other?". The parallel search splits the icons into one slice per
 * subtask of a {@link StructuredTaskScope}; each slice has its own feature buffer, and the model is read-only. A
 * Each slice returns a sealed result record, and the first slice that finds a logo publishes the winner so the other
 * slices can stop cooperatively.
 */
final class LogoSearch {
    static final int SLICES = 4;
    private static final int OTHER = 0;
    private static final int LOGO = 1;
    private static final int[] LEGAL_ACTIONS = {OTHER, LOGO};

    private final IconCatalog catalog;
    private final DecisionModel model;
    private final int[][] features = new int[SLICES][];
    private volatile boolean found;
    private volatile int winner;

    LogoSearch(IconCatalog catalog, DecisionModel model) {
        this.catalog = catalog;
        this.model = model;
        for (int slice = 0; slice < SLICES; slice++) {
            features[slice] = new int[catalog.grid() * catalog.grid()];
        }
    }

    /** One pass with the icons split over {@value #SLICES} subtasks; returns the first logo index, or -1. */
    int parallel() throws InterruptedException, ExecutionException {
        found = false;
        winner = -1;
        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.<SearchResult>allSuccessfulOrThrow())) {
            scope.fork(() -> searchSlice(0));
            scope.fork(() -> searchSlice(1));
            scope.fork(() -> searchSlice(2));
            scope.fork(() -> searchSlice(3));
            scope.join();
            return winner;
        }
    }

    /** How many icons the last successful search called a logo: one winner. */
    int matches() {
        return found ? 1 : 0;
    }

    /** Searches the {@code slice}-th of {@value #SLICES} equal runs of icons. */
    private SearchResult searchSlice(int slice) {
        int count = catalog.count();
        return searchSlice(slice * count / SLICES, (slice + 1) * count / SLICES, features[slice]);
    }

    private SearchResult searchSlice(int from, int to, int[] buffer) {
        for (int icon = from; icon < to; icon++) {
            if (found) {
                return new NoLogoFound();
            }
            catalog.features(icon, buffer);
            if (model.evaluate(buffer, LEGAL_ACTIONS) == LOGO) {
                synchronized (this) {
                    if (!found) {
                        winner = icon;
                        found = true;
                    }
                }
                return new Found(icon);
            }
        }
        return new NoLogoFound();
    }

    private sealed interface SearchResult permits Found, NoLogoFound {
    }

    private record NoLogoFound() implements SearchResult {
    }

    private record Found(int icon) implements SearchResult {
    }
}
