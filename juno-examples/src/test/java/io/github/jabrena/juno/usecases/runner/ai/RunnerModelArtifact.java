package io.github.jabrena.juno.usecases.runner.ai;

import io.github.jabrena.juno.dm.JevModelCodec;
import io.github.jabrena.juno.dm.QuantizedJevModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes the runner's JEV1 machine player, trained by {@link RunnerJevTraining}, to the path given, the tracked
 * {@code juno-ai/juno-models/src/main/resources/dm/RUNNER.JEV}. Run from the repository root after
 * {@code ./mvnw -pl juno-examples test-compile}, with the test classpath.
 */
public final class RunnerModelArtifact {
    private RunnerModelArtifact() {
    }

    public static void main(String[] arguments) throws IOException {
        QuantizedJevModel model = RunnerJevTraining.train();
        Files.write(Path.of(arguments[0]), new JevModelCodec().write(model));
        System.out.println("mean score over 10 runs: " + RunnerJevTraining.meanScore(model, 10, 6_000));
    }
}
