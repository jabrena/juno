package io.github.jabrena.juno.usecases.ai.dm.runner.model;

/**
 * One game of the runner: moves the robot, the obstacles and the backdrop each frame, keeps the score and the best
 * score, and ends the run on a collision. It also keeps the local time, once it is known, running it forward with the
 * board's clock so the scenery follows the part of the day.
 *
 * @since 0.3.0
 */
public final class RunnerModel {
    /** The y coordinate of the ground line: the robot's feet and the obstacles' bases stand on it. */
    public static final int GROUND_Y = 140;
    /** Speed in pixels per frame at the start of a run, and the most it reaches. */
    private static final int START_SPEED = 4;
    private static final int MAX_SPEED = 10;
    /** Points between speed-ups. */
    private static final int POINTS_PER_SPEED_UP = 250;
    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int MILLIS_PER_MINUTE = 60 * 1000;

    private final Robot robot = new Robot(GROUND_Y);
    private final Obstacles obstacles;
    private final Backdrop backdrop;
    private boolean running;
    private int frames;
    private int score;
    private int best;
    private int speed;
    private boolean timeKnown;
    private int syncedMinute;
    private int syncedMillis;
    private int minuteOfDay;
    private int period = DayPeriod.NIGHT;
    private String timeStatus = "Starting";
    private boolean timeLookupDone;
    private boolean machine;
    private boolean paused;

    /** A game on a field {@code fieldWidth} pixels wide: obstacles enter at its right edge. */
    public RunnerModel(int fieldWidth) {
        this.obstacles = new Obstacles(fieldWidth, GROUND_Y);
        this.backdrop = new Backdrop(fieldWidth);
    }

    /** Puts the robot, the obstacles and the backdrop back where a run begins, without starting one. */
    public void reset() {
        robot.reset();
        obstacles.reset();
        backdrop.reset();
        running = false;
    }

    public void start() {
        reset();
        paused = false;
        frames = 0;
        score = 0;
        speed = START_SPEED;
        running = true;
    }

    /**
     * Advances one frame; {@code jump} is whether a button went down since the previous one, and {@code held} whether a
     * button is down now, which keeps the jump climbing.
     */
    public void step(boolean jump, boolean held) {
        if (!running || paused) {
            return;
        }
        if (jump) {
            robot.jump();
        }
        robot.move(held);
        obstacles.move(speed);
        backdrop.scroll(speed);
        frames++;
        if ((frames & 1) == 0) {
            score++;
            if (score % POINTS_PER_SPEED_UP == 0 && speed < MAX_SPEED) {
                speed++;
            }
        }
        if (obstacles.hits(robot.hitLeft(), robot.hitTop(), robot.hitRight(), robot.bottom())) {
            running = false;
            if (score > best) {
                best = score;
            }
        }
    }

    /**
     * Takes {@code other}'s run: robot, obstacles with their random sequence, backdrop, score and speed. A copy then
     * plays ahead, as a planner does to see whether a move survives, without touching the run on screen.
     */
    public void copyFrom(RunnerModel other) {
        robot.copyFrom(other.robot);
        obstacles.copyFrom(other.obstacles);
        backdrop.copyFrom(other.backdrop);
        running = other.running;
        frames = other.frames;
        score = other.score;
        best = other.best;
        speed = other.speed;
    }

    /** Holds the run where it is; {@link #step} leaves a paused run alone until {@link #resume()}. */
    public void pause() {
        paused = true;
    }

    public void resume() {
        paused = false;
    }

    public boolean isPaused() {
        return paused;
    }

    /** Whether the decision model plays this run instead of the buttons. */
    public void machine(boolean plays) {
        machine = plays;
    }

    public boolean isMachine() {
        return machine;
    }

    /** The local time is {@code minuteOfDay} minutes past midnight at {@code nowMillis} of the board's clock. */
    public void setLocalTime(int minuteOfDay, int nowMillis) {
        timeKnown = true;
        syncedMinute = minuteOfDay;
        syncedMillis = nowMillis;
        tick(nowMillis);
    }

    /** Runs the local time forward to {@code nowMillis}; the period stays night while the time is unknown. */
    public void tick(int nowMillis) {
        if (!timeKnown) {
            return;
        }
        minuteOfDay = (syncedMinute + (nowMillis - syncedMillis) / MILLIS_PER_MINUTE) % MINUTES_PER_DAY;
        period = DayPeriod.ofMinute(minuteOfDay);
    }

    /** What the time lookup is doing, for the splash screen to show. */
    public void timeStatus(String status) {
        timeStatus = status;
    }

    public String timeStatus() {
        return timeStatus;
    }

    /** The lookup ended, with the local time set or, on any failure, left unknown so the game stays at night. */
    public void finishTimeLookup() {
        timeLookupDone = true;
    }

    public boolean isTimeLookupDone() {
        return timeLookupDone;
    }

    public boolean isTimeKnown() {
        return timeKnown;
    }

    public int minuteOfDay() {
        return minuteOfDay;
    }

    /** One of the {@link DayPeriod} constants. */
    public int period() {
        return period;
    }

    public boolean isRunning() {
        return running;
    }

    public int score() {
        return score;
    }

    public int best() {
        return best;
    }

    public int speed() {
        return speed;
    }

    public Robot robot() {
        return robot;
    }

    public Obstacles obstacles() {
        return obstacles;
    }

    public Backdrop backdrop() {
        return backdrop;
    }
}
