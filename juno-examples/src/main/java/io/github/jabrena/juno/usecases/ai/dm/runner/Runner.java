package io.github.jabrena.juno.usecases.ai.dm.runner;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.ai.dm.runner.ai.MachinePlayer;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.service.LocalTimeService;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.GameOverView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.ModeView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.PauseView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.PlayView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.RunnerViews;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.SplashView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.TitleView;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.mvc.ButtonViewRouter;

/**
 * An endless runner on the T-Display-S3's 320x170 panel, in model-view-controller form: {@link RunnerModel} holds the
 * game, a title, a play and a game-over view draw it, and a {@link ButtonViewRouter} runs the frames and hands each
 * button press to the active view. Press either button to start and to jump, and hold it to jump higher; the run ends
 * when the robot hits an obstacle. Before each run KEY chooses between HUMAN and MACHINE and BOOT starts it; in a
 * machine run BOOT pauses, with the same two buttons to continue or go back to the title. MACHINE is a JDM1 decision
 * model trained to survive the game, linked at build time with
 * {@code -Djuno.dm.model=src/main/resources/ai/dm/RUNNER.JDM1}.
 *
 * <p>While a splash screen plays a time-lapse of the day, the board joins Wi-Fi with the {@code wifi.ssid} and {@code wifi.password} from its secret store,
 * geolocates its public IP and asks for the local time there; the scenery is then painted for the morning, the
 * afternoon, the evening or the night, and follows the clock from run to run. Without secrets, without a connection,
 * or on any failure along the way, it stays at night. Every object is created here, once: the frame loop allocates
 * nothing.
 *
 * @since 0.3.0
 */
@Board(LilygoTDisplayS3Board.class)
public final class Runner {
    /** One frame every 25 ms: 40 frames per second. */
    private static final int FRAME_MILLIS = 25;

    private Runner() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Button[] buttons = MCU.getButtons();
        Serial.print("Runner: ");
        Serial.print(display.width());
        Serial.print("x");
        Serial.print(display.height());
        Serial.print(" display, ");
        Serial.print(buttons.length);
        Serial.println(" buttons");

        RunnerModel model = new RunnerModel(display.width());
        Clock clock = MCU.getClock();
        Stage stage = new Stage(display, model);
        MachinePlayer machine = new MachinePlayer(MCU.getDecisionModel());
        Serial.println(machine.begin() ? "Machine player: RUNNER.JDM1 loaded" : "Machine player: no model linked");
        ButtonViewRouter router = new ButtonViewRouter(FRAME_MILLIS, buttons, clock);
        router.register(RunnerViews.SPLASH, new SplashView(router, stage, model));
        router.register(RunnerViews.TITLE, new TitleView(router, stage, model));
        router.register(RunnerViews.MODE, new ModeView(router, stage, model, machine));
        router.register(RunnerViews.PLAY, new PlayView(router, stage, model, buttons, machine, clock));
        router.register(RunnerViews.PAUSE, new PauseView(router, stage, model));
        router.register(RunnerViews.GAME_OVER, new GameOverView(router, stage, model));
        router.background(new LocalTimeService(MCU.getWifi(), MCU.getSecretStore(), model, clock));
        router.start(RunnerViews.SPLASH);
        router.run();
    }
}
