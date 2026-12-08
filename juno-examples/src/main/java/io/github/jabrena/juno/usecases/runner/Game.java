package io.github.jabrena.juno.usecases.runner;

/** One run: moves the robot and the obstacles each frame, keeps the score, and ends the run on a collision. */
final class Game {
    /** Speed in pixels per frame at the start of a run, and the most it reaches. */
    private static final int START_SPEED = 4;
    private static final int MAX_SPEED = 10;
    /** Points between speed-ups. */
    private static final int POINTS_PER_SPEED_UP = 250;

    private final Scene scene;
    private final Robot robot;
    private final Obstacles obstacles;
    private final Hud hud;
    private boolean running;
    private int frames;
    private int score;
    private int best;
    private int speed;

    Game(Scene scene, Robot robot, Obstacles obstacles, Hud hud) {
        this.scene = scene;
        this.robot = robot;
        this.obstacles = obstacles;
        this.hud = hud;
    }

    void showTitle() {
        scene.drawBackground();
        robot.reset();
        robot.draw();
        hud.showTitle();
    }

    void start() {
        scene.drawBackground();
        robot.reset();
        obstacles.reset();
        frames = 0;
        score = 0;
        speed = START_SPEED;
        running = true;
        robot.draw();
        hud.drawScore(score, best);
    }

    /** Advances one frame; {@code jump} is whether a button went down since the previous one. */
    void step(boolean jump) {
        if (jump) {
            robot.jump();
        }
        robot.move();
        obstacles.move(speed);
        scene.scroll(speed);
        robot.draw();
        frames++;
        if ((frames & 1) == 0) {
            score++;
            if (score % 10 == 0) {
                hud.drawScore(score, best);
            }
            if (score % POINTS_PER_SPEED_UP == 0 && speed < MAX_SPEED) {
                speed++;
            }
        }
        if (obstacles.hits(robot.left(), robot.top(), robot.right(), robot.bottom())) {
            running = false;
            if (score > best) {
                best = score;
            }
            robot.drawCrashed();
            hud.drawScore(score, best);
            hud.showGameOver();
        }
    }

    boolean isRunning() {
        return running;
    }

    int score() {
        return score;
    }

    int best() {
        return best;
    }
}
