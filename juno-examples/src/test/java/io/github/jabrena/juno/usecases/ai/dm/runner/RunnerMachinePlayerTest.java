package io.github.jabrena.juno.usecases.ai.dm.runner;

import io.github.jabrena.juno.dm.JdmModelCodec;
import io.github.jabrena.juno.dm.QuantizedJdmModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.ai.RunnerFeatures;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Obstacles;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.Robot;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Runner machine player")
class RunnerMachinePlayerTest {
    /** The tracked model the board links with {@code -Djuno.dm.model}, from juno-examples' working directory. */
    private static final Path TRACKED = Path.of("src/main/resources/ai/dm/RUNNER.JDM1");

    @Test
    @DisplayName("The tracked RUNNER.JDM1 is what the training produces today")
    void shouldMatchTheTrainedModel() throws IOException {
        byte[] trained = new JdmModelCodec().write(RunnerJdmTraining.train());

        assertThat(Files.readAllBytes(TRACKED))
                .as("regenerate it with RunnerModelArtifact after changing the game or the features")
                .isEqualTo(trained);
    }

    @Test
    @DisplayName("The model has the board's two actions over the runner's one-hot features")
    void shouldMatchTheBoardEncoding() throws IOException {
        QuantizedJdmModel model = tracked();

        assertThat(model.actionCount()).isEqualTo(RunnerFeatures.ACTIONS);
        assertThat(model.featureCount()).isEqualTo(RunnerFeatures.COUNT);
    }

    @Test
    @DisplayName("The machine survives long runs at every speed, where never jumping dies at the first obstacle")
    void shouldSurviveLongRuns() throws IOException {
        int machine = RunnerJdmTraining.meanScore(tracked(), 10, 20_000);

        assertThat(machine).isGreaterThanOrEqualTo(9_000);
        assertThat(neverJumping()).isLessThan(100);
    }

    @Test
    @DisplayName("The machine jumps only as high as each obstacle needs: low for crates, higher for pillars")
    void shouldMatchTheEffortToTheObstacle() throws IOException {
        int[] peaks = peakPerKind(tracked());

        assertThat(peaks[Obstacles.CRATE]).isEqualTo(peaks[Obstacles.CRATE_ROW]);
        assertThat(peaks[Obstacles.PILLAR]).isGreaterThan(peaks[Obstacles.CRATE]);
        assertThat(peaks[Obstacles.TALL_PILLAR]).isGreaterThan(peaks[Obstacles.PILLAR]);
        assertThat(peaks[Obstacles.TALL_PILLAR]).isGreaterThanOrEqualTo(Obstacles.height(Obstacles.TALL_PILLAR));
    }

    @Test
    @DisplayName("Encoding sets exactly one feature and clears the one set before")
    void shouldSetOneFeature() {
        RunnerModel game = new RunnerModel(RunnerJdmTraining.FIELD_WIDTH);
        RunnerFeatures features = new RunnerFeatures();
        game.start();

        for (int frame = 0; frame < 200 && game.isRunning(); frame++) {
            int[] state = features.encode(game);
            int ones = 0;
            for (int value : state) {
                ones += value;
            }
            assertThat(ones).isEqualTo(1);
            assertThat(state[RunnerFeatures.index(game)]).isEqualTo(1);
            game.step(false, false);
        }
    }

    @Test
    @DisplayName("A copied run meets the same future as the original")
    void shouldPlayACopyLikeTheOriginal() {
        RunnerModel original = new RunnerModel(RunnerJdmTraining.FIELD_WIDTH);
        original.start();
        for (int frame = 0; frame < 50; frame++) {
            original.step(frame == 10, frame < 14);
        }
        RunnerModel copy = new RunnerModel(RunnerJdmTraining.FIELD_WIDTH);

        copy.copyFrom(original);
        while (original.isRunning()) {
            original.step(false, false);
            copy.step(false, false);
        }

        assertThat(copy.isRunning()).isFalse();
        assertThat(copy.score()).isEqualTo(original.score());
    }

    /** The highest peak of the machine's jumps over each kind of obstacle, in pixels, over one long run. */
    private static int[] peakPerKind(QuantizedJdmModel model) {
        RunnerJdmTraining.MachinePolicy policy = new RunnerJdmTraining.MachinePolicy(model);
        RunnerModel game = new RunnerModel(RunnerJdmTraining.FIELD_WIDTH);
        int[] peaks = new int[Obstacles.KINDS];
        game.start();
        boolean pressed = false;
        int kind = -1;
        int peak = 0;
        for (int frame = 0; frame < 20_000 && game.isRunning(); frame++) {
            boolean wasAirborne = game.robot().isAirborne();
            if (!wasAirborne) {
                kind = nextKind(game);
            }
            boolean press = policy.press(game);
            RunnerOracle.play(game, pressed, press);
            pressed = press;
            if (game.robot().isAirborne()) {
                peak = Math.max(peak, game.robot().altitude());
            } else if (wasAirborne) {
                if (kind >= 0) {
                    peaks[kind] = Math.max(peaks[kind], peak);
                }
                peak = 0;
            }
        }
        return peaks;
    }

    private static int nextKind(RunnerModel game) {
        Obstacles obstacles = game.obstacles();
        int next = -1;
        for (int slot = 0; slot < Obstacles.SLOTS; slot++) {
            boolean ahead = obstacles.isActive(slot) && obstacles.x(slot) + Obstacles.width(obstacles.kind(slot)) > Robot.X;
            if (ahead && (next < 0 || obstacles.x(slot) < obstacles.x(next))) {
                next = slot;
            }
        }
        return next < 0 ? -1 : obstacles.kind(next);
    }

    private static QuantizedJdmModel tracked() throws IOException {
        return new JdmModelCodec().read(Files.readAllBytes(TRACKED));
    }

    private static int neverJumping() {
        RunnerModel game = new RunnerModel(RunnerJdmTraining.FIELD_WIDTH);
        game.start();
        while (game.isRunning()) {
            game.step(false, false);
        }
        return game.score();
    }
}
