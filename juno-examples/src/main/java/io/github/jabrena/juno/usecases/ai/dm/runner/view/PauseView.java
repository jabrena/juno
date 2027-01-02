package io.github.jabrena.juno.usecases.ai.dm.runner.view;

import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Hud;
import io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage;
import io.github.jabrena.juno.util.mvc.ButtonView;
import io.github.jabrena.juno.util.mvc.Navigator;

/**
 * A machine run on hold: a box over the frozen frame offers CONTINUE, which resumes the same run, or TITLE, which ends
 * it. As in the mode menu, KEY moves the choice and BOOT confirms it.
 *
 * @since 0.3.0
 */
public final class PauseView implements ButtonView {
    private final Navigator navigator;
    private final RunnerModel model;
    private final Hud hud;
    private boolean continueChosen;

    public PauseView(Navigator navigator, Stage stage, RunnerModel model) {
        this.navigator = navigator;
        this.model = model;
        this.hud = stage.hud();
    }

    @Override
    public void enter() {
        continueChosen = true;
        hud.showPause(continueChosen);
    }

    @Override
    public void render() {
        // Still until a button is pressed.
    }

    @Override
    public void pressed(int button) {
        if (button == RunnerViews.SELECT_BUTTON) {
            continueChosen = !continueChosen;
            hud.showPause(continueChosen);
        } else if (button == RunnerViews.CONFIRM_BUTTON) {
            if (continueChosen) {
                navigator.show(RunnerViews.PLAY);
            } else {
                model.resume();
                Serial.println("Run ended from the pause");
                navigator.show(RunnerViews.TITLE);
            }
        }
    }
}
