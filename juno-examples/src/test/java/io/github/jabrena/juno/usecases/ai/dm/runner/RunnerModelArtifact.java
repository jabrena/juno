package io.github.jabrena.juno.usecases.ai.dm.runner;

import io.github.jabrena.juno.dm.JdmModelCodec;
import io.github.jabrena.juno.dm.QuantizedJdmModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes the runner's JDM1 machine player, trained by {@link RunnerJdmTraining}, to the path given, the tracked
 * {@code juno-examples/src/main/resources/ai/dm/RUNNER.JDM1}. Run from the repository root after
 * {@code ./mvnw -pl juno-examples test-compile}, with the test classpath.
 */
public final class RunnerModelArtifact {
    private RunnerModelArtifact() {
    }

    public static void main(String[] arguments) throws IOException {
        QuantizedJdmModel model = RunnerJdmTraining.train();
        Files.write(Path.of(arguments[0]), new JdmModelCodec().write(model));
        System.out.println("mean score over 10 runs: " + RunnerJdmTraining.meanScore(model, 10, 6_000));
    }
}
