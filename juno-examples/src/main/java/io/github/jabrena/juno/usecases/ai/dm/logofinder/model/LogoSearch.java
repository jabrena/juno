package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import io.github.jabrena.juno.ai.DecisionModel;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

/**
 * Asks the JDM1 model, icon by icon, "logo or other?". The parallel search splits the icons into one slice per
 * subtask of a {@link StructuredTaskScope}; each slice has its own feature buffer, and the model is read-only. The
 * first slice that finds a logo publishes the winner so the other slices can stop cooperatively.
 *
 * @since 0.3.0
 */
final class LogoSearch {
    static final int SLICES = 4;
    private static final int OTHER = 0;
    private static final int LOGO = 1;
    private static final int[] LEGAL_ACTIONS = {OTHER, LOGO};

    private final IconCatalog catalog;
    private final DecisionModel model;
    private final int[][] features = new int[SLICES][];

    LogoSearch(IconCatalog catalog, DecisionModel model) {
        this.catalog = catalog;
        this.model = model;
        for (int slice = 0; slice < SLICES; slice++) {
            features[slice] = new int[catalog.grid() * catalog.grid()];
        }
    }

    /** One pass with the icons split over {@value #SLICES} subtasks; returns the first search result. */
    SearchResult parallel() throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.<Found>anySuccessfulOrThrow())) {
            for (int slice = 0; slice < SLICES; slice++) {
                int current = slice;
                scope.fork(() -> searchSlice(current));
            }
            return scope.join();
        } catch (ExecutionException noLogoFound) {
            return new NoLogoFound();
        }
    }

    /** Searches the {@code slice}-th of {@value #SLICES} equal runs of icons. */
    private Found searchSlice(int slice) throws NoLogoFoundException {
        int count = catalog.count();
        int from = slice * count / SLICES;
        int to = (slice + 1) * count / SLICES;
        int[] buffer = features[slice];
        for (int icon = from; icon < to; icon++) {
            catalog.features(icon, buffer);
            if (model.evaluate(buffer, LEGAL_ACTIONS) == LOGO) {
                return new Found(icon);
            }
        }
        throw new NoLogoFoundException();
    }

    private static final class NoLogoFoundException extends Exception {
    }
}
