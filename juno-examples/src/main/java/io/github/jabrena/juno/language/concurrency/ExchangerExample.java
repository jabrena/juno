package io.github.jabrena.juno.language.concurrency;

import java.util.concurrent.Exchanger;

/**
 * A rendezvous that swaps one value between two participants with an {@link Exchanger}, on the JVM and on the board alike.
 *
 * @since 0.1.0
 */
public final class ExchangerExample {
    private ExchangerExample() {}

    /** Returns the two values observed after exchanging {@code left} and {@code right}. */
    public static String run() throws InterruptedException {
        Exchanger<String> exchanger = new Exchanger<>();
        // One object per participant, not a String[]: Juno lambdas cannot capture an array of references to JDK classes.
        Participant left = new Participant("left");
        Participant right = new Participant("right");
        Thread first = Thread.startVirtualThread(() -> left.exchange(exchanger));
        Thread second = Thread.startVirtualThread(() -> right.exchange(exchanger));
        first.join();
        second.join();
        return left.observed + ":" + right.observed;
    }

    private static final class Participant {
        private final String offered;
        private String observed = "";

        Participant(String offered) {
            this.offered = offered;
        }

        void exchange(Exchanger<String> exchanger) {
            try {
                observed = exchanger.exchange(offered);
            } catch (InterruptedException interrupted) {
                // Nothing interrupts the participants; one that were interrupted would observe nothing.
                return;
            }
        }
    }
}
