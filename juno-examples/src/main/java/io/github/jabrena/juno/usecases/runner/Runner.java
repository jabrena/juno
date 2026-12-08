package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;

/**
 * An endless runner on the T-Display-S3's 320x170 panel. Press either button to start and to jump; the run ends when the
 * robot hits an obstacle, and a press starts the next one. Every object is created here, once: the game loop allocates
 * nothing.
 */
@Board(LilygoTDisplayS3Board.class)
public final class Runner {
    /** One frame every 25 ms: 40 frames per second. */
    private static final int FRAME_MILLIS = 25;
    /** How long the game-over screen ignores the buttons, so the press that crashed does not restart at once. */
    private static final int GAME_OVER_PAUSE_MILLIS = 600;

    private Runner() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Thread.sleep(1000);

        Display display = MCU.getDisplay();
        Clock clock = MCU.getClock();
        Button[] buttons = MCU.getButtons();
        Serial.print("Runner: ");
        Serial.print(display.width());
        Serial.print("x");
        Serial.print(display.height());
        Serial.print(" display, ");
        Serial.print(buttons.length);
        Serial.println(" buttons");

        Scene scene = new Scene(display);
        Robot robot = new Robot(display, Scene.GROUND_Y);
        Obstacles obstacles = new Obstacles(display, Scene.GROUND_Y);
        Hud hud = new Hud(display);
        Game game = new Game(scene, robot, obstacles, hud);

        game.showTitle();
        while (true) {
            waitForPress(buttons);
            game.start();
            Serial.println("Run started");
            int nextFrame = clock.millis();
            while (game.isRunning()) {
                game.step(anyPressed(buttons));
                nextFrame += FRAME_MILLIS;
                int wait = nextFrame - clock.millis();
                if (wait > 0) {
                    Thread.sleep(wait);
                } else {
                    nextFrame = clock.millis();
                }
            }
            Serial.print("Game over, score ");
            Serial.print(game.score());
            Serial.print(", best ");
            Serial.println(game.best());
            Thread.sleep(GAME_OVER_PAUSE_MILLIS);
            anyPressed(buttons);
        }
    }

    /** Whether any button went down since the last frame. Every button is asked, so none keeps a stale press. */
    private static boolean anyPressed(Button[] buttons) {
        boolean pressed = false;
        for (Button button : buttons) {
            if (button.wasPressed()) {
                pressed = true;
            }
        }
        return pressed;
    }

    private static void waitForPress(Button[] buttons) throws InterruptedException {
        while (!anyPressed(buttons)) {
            Thread.sleep(10);
        }
    }
}
