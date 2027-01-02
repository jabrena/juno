package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import io.github.jabrena.juno.hardware.time.Clock;

/**
 * Decorates a {@link Search} with timing: runs it until it finds the logo, at most {@value #RUNS} times, and keeps the
 * average time of one run.
 *
 * @since 0.3.0
 */
public final class TimedSearch implements Search {
    private static final int RUNS = 5;

    private final Search search;
    private final Clock clock;
    private int micros;

    public TimedSearch(Search search, Clock clock) {
        this.search = search;
        this.clock = clock;
    }

    /** Runs the decorated search until it finds the logo, at most {@value #RUNS} times, and returns the last result. */
    @Override
    public SearchResult find() {
        int start = clock.micros();
        SearchResult result = null;
        int runs = 0;
        while (runs < RUNS) {
            result = search.find();
            runs++;
            if (result instanceof Found) {
                break;
            }
        }
        micros = (clock.micros() - start) / runs;
        return result;
    }

    /** How long one run of the last {@link #find()} took, in microseconds. */
    public int micros() {
        return micros;
    }
}
