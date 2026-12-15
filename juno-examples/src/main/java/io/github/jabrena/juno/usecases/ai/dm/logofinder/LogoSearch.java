package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.ai.DecisionModel;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

/**
 * Asks the JEV model, icon by icon, "logo or other?". The parallel search splits the icons into one slice per
 * subtask of a {@link StructuredTaskScope}; each slice has its own feature buffer and result slot, and the model is
 * read-only, so the subtasks share nothing they write. The owner reads the slots only after the scope has joined.
 */
final class LogoSearch {
    static final int SLICES = 4;
    private static final int OTHER = 0;
    private static final int LOGO = 1;
    private static final int[] LEGAL_ACTIONS = {OTHER, LOGO};

    private final IconCatalog catalog;
    private final DecisionModel model;
    private final int[][] features = new int[SLICES][];
    private final int[] firstFound = new int[SLICES];
    private final int[] foundCount = new int[SLICES];

    LogoSearch(IconCatalog catalog, DecisionModel model) {
        this.catalog = catalog;
        this.model = model;
        for (int slice = 0; slice < SLICES; slice++) {
            features[slice] = new int[catalog.grid() * catalog.grid()];
        }
    }

    /** One pass with the icons split over {@value #SLICES} subtasks; returns the logo's icon index, or -1. */
    int parallel() throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.open()) {
            scope.fork(() -> searchSlice(0));
            scope.fork(() -> searchSlice(1));
            scope.fork(() -> searchSlice(2));
            scope.fork(() -> searchSlice(3));
            scope.join();
        }
        for (int slice = 0; slice < SLICES; slice++) {
            if (foundCount[slice] > 0) {
                return firstFound[slice];
            }
        }
        return -1;
    }

    /** How many icons the last search called a logo: 1 when the model is sure. */
    int matches() {
        int total = 0;
        for (int slice = 0; slice < SLICES; slice++) {
            total += foundCount[slice];
        }
        return total;
    }

    /** Searches the {@code slice}-th of {@value #SLICES} equal runs of icons. */
    private void searchSlice(int slice) {
        int count = catalog.count();
        searchSlice(slice, slice * count / SLICES, (slice + 1) * count / SLICES);
    }

    private void searchSlice(int slice, int from, int to) {
        int[] buffer = features[slice];
        int found = 0;
        int first = -1;
        for (int icon = from; icon < to; icon++) {
            catalog.features(icon, buffer);
            if (model.evaluate(buffer, LEGAL_ACTIONS) == LOGO) {
                if (found == 0) {
                    first = icon;
                }
                found++;
            }
        }
        firstFound[slice] = first;
        foundCount[slice] = found;
    }
}
