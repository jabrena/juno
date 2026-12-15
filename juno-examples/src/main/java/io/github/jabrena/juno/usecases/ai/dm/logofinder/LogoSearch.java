package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.ai.DecisionModel;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

/**
 * Asks the JEV model, icon by icon, "logo or other?". The parallel search splits the icons into one slice per
 * subtask of a {@link StructuredTaskScope}; each slice has its own feature buffer, and the model is read-only. A
 * slice completes successfully only when it finds a logo, so the scope's {@code anySuccessfulOrThrow} policy returns
 * the first successful task and cancels the remaining slices.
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
            scope.fork(() -> searchSlice(0));
            scope.fork(() -> searchSlice(1));
            scope.fork(() -> searchSlice(2));
            scope.fork(() -> searchSlice(3));
            Found result = scope.join();
            return result;
        } catch (ExecutionException noLogoFound) {
            return new NoLogoFound();
        }
    }

    /** How many icons the last successful search called a logo: one winner. */
    int matches(SearchResult result) {
        return result instanceof Found ? 1 : 0;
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
