package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.time.Clock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FrameRateTest {

    /** A clock the test moves by hand. */
    private static final class ManualClock implements Clock {
        private int millis;

        @Override
        public int millis() {
            return millis;
        }

        @Override
        public int micros() {
            return millis * 1000;
        }
    }

    @Test
    @DisplayName("Forty frames 25 ms apart read as 40 frames per second once the second closes")
    void shouldReadFramesPerSecond() {
        ManualClock clock = new ManualClock();
        FrameRate rate = new FrameRate(clock);
        rate.restart();

        int closed = 0;
        for (int frame = 0; frame < 40; frame++) {
            clock.millis += 25;
            closed += rate.tick() ? 1 : 0;
        }

        assertThat(closed).isEqualTo(1);
        assertThat(rate.perSecond()).isEqualTo(40);
    }

    @Test
    @DisplayName("Slow frames lower the reading, and a restart drops the time spent away from the run")
    void shouldFollowSlowFramesAndRestart() {
        ManualClock clock = new ManualClock();
        FrameRate rate = new FrameRate(clock);
        rate.restart();
        for (int frame = 0; frame < 20; frame++) {
            clock.millis += 50;
            rate.tick();
        }
        assertThat(rate.perSecond()).isEqualTo(20);

        clock.millis += 5_000;
        rate.restart();
        boolean closed = false;
        for (int frame = 0; frame < 40 && !closed; frame++) {
            clock.millis += 25;
            closed = rate.tick();
        }
        assertThat(rate.perSecond()).isEqualTo(40);
    }
}
