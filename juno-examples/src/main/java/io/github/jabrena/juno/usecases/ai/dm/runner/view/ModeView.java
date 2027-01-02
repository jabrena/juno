package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.ai.dm.runner.ai.MachinePlayer;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Hud;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Palette;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.RobotSprite;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Scenery;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * Chooses who plays the next run: KEY, the button players reach first, moves the choice between HUMAN and MACHINE,
 * and BOOT starts the run. {@code MCU.getButtons()} lists BOOT first, so the roles go by index 1 and 0. MACHINE is the
 * JDM1 model; when the build linked none it cannot be chosen.
 *
 * @since 0.3.0
 */
public final class ModeView implements ButtonView {

    private final Navigator navigator;
    private final RunnerModel model;
    private final Palette palette;
    private final MachinePlayer machine;
    private final Scenery scenery;
    private final RobotSprite robot;
    private final Hud hud;
    private boolean machineChosen;

    public ModeView(Navigator navigator, Stage stage, RunnerModel model, MachinePlayer machine) {
        this.navigator = navigator;
        this.model = model;
        this.palette = stage.palette();
        this.machine = machine;
        this.scenery = stage.scenery();
        this.robot = stage.robot();
        this.hud = stage.hud();
    }

    @Override
    public void enter() {
        model.reset();
        palette.use(model.period());
        scenery.drawAll();
        robot.reset();
        robot.draw();
        machineChosen = model.isMachine() && machine.isReady();
        hud.showModes(machineChosen, machine.isReady());
    }

    @Override
    public void render() {
        // Still until a button is pressed.
    }

    @Override
    public void pressed(int button) {
        Serial.print("Mode: button ");
        Serial.println(button);
        if (button == RunnerViews.SELECT_BUTTON && machine.isReady()) {
            machineChosen = !machineChosen;
            hud.showModes(machineChosen, true);
        } else if (button == RunnerViews.CONFIRM_BUTTON) {
            model.machine(machineChosen);
            navigator.show(RunnerViews.PLAY);
        }
    }
}
