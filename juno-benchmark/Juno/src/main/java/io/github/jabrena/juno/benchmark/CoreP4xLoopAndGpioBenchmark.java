package io.github.jabrena.juno.benchmark;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;

/**
 * {@link LoopAndGpioBenchmark} for the M5Stack CoreP4X, which has no built-in LED: it toggles G39 on the M5-Bus, which
 * nothing on the board uses. A class of its own, because choosing the pin at run time costs RAM the UNO R3 lacks.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xLoopAndGpioBenchmark {
    private static final int FREE_PIN = 39;

    private CoreP4xLoopAndGpioBenchmark() {
    }

    public static void main(String[] args) {
        LoopAndGpioBenchmark.run(FREE_PIN);
    }
}
