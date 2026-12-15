package io.github.jabrena.juno.usecases.ai.dm.runner.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Runner model")
class RunnerModelTest {
    private static final int FIELD_WIDTH = 320;

    @Test
    @DisplayName("A tap hops over a crate but not a pillar, and holding the button gives the full jump")
    void shouldJumpHigherTheLongerTheButtonIsHeld() {
        int tap = peakHeight(0);
        int medium = peakHeight(6);
        int full = peakHeight(Integer.MAX_VALUE);

        assertThat(tap).isBetween(Obstacles.height(Obstacles.CRATE), Obstacles.height(Obstacles.PILLAR) - 1);
        assertThat(medium).isGreaterThan(tap).isLessThan(full);
        assertThat(full).isGreaterThanOrEqualTo(95);
    }

    @Test
    @DisplayName("A jump lands back on the ground")
    void shouldLandAfterAJump() {
        Robot robot = new Robot(RunnerModel.GROUND_Y);
        robot.jump();
        for (int frame = 0; frame < 64; frame++) {
            robot.move(true);
        }

        assertThat(robot.isAirborne()).isFalse();
        assertThat(robot.bottom()).isEqualTo(RunnerModel.GROUND_Y);
    }

    @Test
    @DisplayName("A run that never jumps ends on the first obstacle and records the best score")
    void shouldEndTheRunOnACollision() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.start();

        int frames = runUntilCrash(model);

        assertThat(frames).isLessThan(1000);
        assertThat(model.isRunning()).isFalse();
        assertThat(model.score()).isPositive();
        assertThat(model.best()).isEqualTo(model.score());
    }

    @Test
    @DisplayName("A new run starts from zero and keeps the best score")
    void shouldKeepTheBestScoreAcrossRuns() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.start();
        runUntilCrash(model);
        int best = model.best();

        model.start();

        assertThat(model.isRunning()).isTrue();
        assertThat(model.score()).isZero();
        assertThat(model.best()).isEqualTo(best);
    }

    @Test
    @DisplayName("A finished run stands still")
    void shouldNotMoveAfterTheRunEnds() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.start();
        runUntilCrash(model);
        int score = model.score();

        model.step(true, true);

        assertThat(model.score()).isEqualTo(score);
        assertThat(model.robot().isAirborne()).isFalse();
    }

    @Test
    @DisplayName("Near clouds drift slower than the ground, and far clouds slower still")
    void shouldScrollTheBackdropInParallax() {
        Backdrop backdrop = new Backdrop(FIELD_WIDTH);
        backdrop.reset();
        int pebble = backdrop.pebbleX(Backdrop.PEBBLES - 1);
        int far = backdrop.cloudX(0);
        int near = backdrop.cloudX(1);

        for (int frame = 0; frame < 16; frame++) {
            backdrop.scroll(4);
        }

        assertThat(pebble - backdrop.pebbleX(Backdrop.PEBBLES - 1)).isEqualTo(64);
        assertThat(near - backdrop.cloudX(1)).isEqualTo(24);
        assertThat(far - backdrop.cloudX(0)).isEqualTo(12);
    }

    @Test
    @DisplayName("A cloud that drifts off the left edge comes back from the right")
    void shouldWrapCloudsRound() {
        Backdrop backdrop = new Backdrop(FIELD_WIDTH);
        backdrop.reset();
        int previous = backdrop.cloudX(0);
        boolean wrapped = false;

        for (int frame = 0; frame < 2000 && !wrapped; frame++) {
            backdrop.scroll(4);
            wrapped = backdrop.cloudX(0) > previous;
            previous = backdrop.cloudX(0);
        }

        assertThat(wrapped).isTrue();
        assertThat(backdrop.cloudX(0)).isGreaterThanOrEqualTo(FIELD_WIDTH);
    }

    @Test
    @DisplayName("The day splits into morning, afternoon, evening and night")
    void shouldSplitTheDayIntoPeriods() {
        assertThat(DayPeriod.ofMinute(5 * 60 + 59)).isEqualTo(DayPeriod.NIGHT);
        assertThat(DayPeriod.ofMinute(6 * 60)).isEqualTo(DayPeriod.MORNING);
        assertThat(DayPeriod.ofMinute(12 * 60)).isEqualTo(DayPeriod.AFTERNOON);
        assertThat(DayPeriod.ofMinute(18 * 60)).isEqualTo(DayPeriod.EVENING);
        assertThat(DayPeriod.ofMinute(21 * 60)).isEqualTo(DayPeriod.NIGHT);
        assertThat(DayPeriod.ofMinute(0)).isEqualTo(DayPeriod.NIGHT);
    }

    @Test
    @DisplayName("Without a known local time the game stays at night")
    void shouldStayAtNightWhenTheTimeIsUnknown() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.finishTimeLookup();

        model.tick(13 * 60 * 60 * 1000);

        assertThat(model.isTimeKnown()).isFalse();
        assertThat(model.period()).isEqualTo(DayPeriod.NIGHT);
    }

    @Test
    @DisplayName("The local time runs forward with the board clock and wraps past midnight")
    void shouldRunTheLocalTimeForward() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.setLocalTime(11 * 60 + 30, 5_000);
        assertThat(model.period()).isEqualTo(DayPeriod.MORNING);

        model.tick(5_000 + 30 * 60_000);
        assertThat(model.minuteOfDay()).isEqualTo(12 * 60);
        assertThat(model.period()).isEqualTo(DayPeriod.AFTERNOON);

        model.tick(5_000 + 13 * 60 * 60_000);
        assertThat(model.minuteOfDay()).isEqualTo(30);
        assertThat(model.period()).isEqualTo(DayPeriod.NIGHT);
    }

    @Test
    @DisplayName("A paused run stands still and carries on from the same frame once resumed")
    void shouldHoldAPausedRun() {
        RunnerModel model = new RunnerModel(FIELD_WIDTH);
        model.start();
        model.step(false, false);
        model.step(false, false);
        int score = model.score();

        model.pause();
        model.step(true, true);
        model.step(false, false);

        assertThat(model.score()).isEqualTo(score);
        assertThat(model.robot().isAirborne()).isFalse();
        model.resume();
        model.step(false, false);
        model.step(false, false);
        assertThat(model.score()).isEqualTo(score + 1);
    }

    /** How many pixels the feet rise when the button is held for {@code heldFrames} frames after take-off. */
    private static int peakHeight(int heldFrames) {
        Robot robot = new Robot(RunnerModel.GROUND_Y);
        robot.jump();
        int highest = RunnerModel.GROUND_Y;
        for (int frame = 0; frame < 64; frame++) {
            robot.move(frame < heldFrames);
            highest = Math.min(highest, robot.bottom());
        }
        return RunnerModel.GROUND_Y - highest;
    }

    private static int runUntilCrash(RunnerModel model) {
        int frames = 0;
        while (model.isRunning() && frames < 10_000) {
            model.step(false, false);
            frames++;
        }
        return frames;
    }
}
