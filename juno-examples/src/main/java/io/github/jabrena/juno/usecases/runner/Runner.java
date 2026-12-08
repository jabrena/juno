package io.github.jabrena.juno.usecases.runner;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.runner.service.LocalTimeService;
import io.github.jabrena.juno.usecases.runner.view.GameOverView;
import io.github.jabrena.juno.usecases.runner.view.Palette;
import io.github.jabrena.juno.usecases.runner.view.PlayView;
import io.github.jabrena.juno.usecases.runner.view.RunnerViews;
import io.github.jabrena.juno.usecases.runner.view.SplashView;
import io.github.jabrena.juno.usecases.runner.view.TitleView;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.mvc.ButtonViewRouter;

/**
 * An endless runner on the T-Display-S3's 320x170 panel, in model-view-controller form: {@link RunnerModel} holds the
 * game, a title, a play and a game-over view draw it, and a {@link ButtonViewRouter} runs the frames and hands each
 * button press to the active view. Press either button to start and to jump, and hold it to jump higher; the run ends
 * when the robot hits an obstacle, and a press starts the next one.
 *
 * <p>While a splash screen plays a time-lapse of the day, the board joins Wi-Fi with the {@code wifi.ssid} and {@code wifi.password} from its secret store,
 * geolocates its public IP and asks for the local time there; the scenery is then painted for the morning, the
 * afternoon, the evening or the night, and follows the clock from run to run. Without secrets, without a connection,
 * or on any failure along the way, it stays at night. Every object is created here, once: the frame loop allocates
 * nothing.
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
        Palette palette = new Palette();
        ButtonViewRouter router = new ButtonViewRouter(FRAME_MILLIS, buttons, clock);
        router.register(RunnerViews.SPLASH, new SplashView(router, display, model, palette));
        router.register(RunnerViews.TITLE, new TitleView(router, display, model, palette));
        router.register(RunnerViews.PLAY, new PlayView(router, display, model, palette, buttons));
        router.register(RunnerViews.GAME_OVER, new GameOverView(router, display, model, palette));
        router.background(new LocalTimeService(MCU.getWifi(), MCU.getSecretStore(), model, clock));
        router.start(RunnerViews.SPLASH);
        router.run();
    }
}
