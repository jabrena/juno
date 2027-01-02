package io.github.jabrena.juno.usecases.lichess.challenge;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.lichess.commons.LichessViews;
import io.github.jabrena.juno.util.mvc.Navigator;
import io.github.jabrena.juno.util.mvc.View;

/**
 * The puzzle controller/view: translates touch coordinates to board squares and delegates rules to the model.
 *
 * @since 0.1.0
 */
public final class ChallengeView implements View {
    private static final int FEEDBACK_MILLIS = 1500;

    private final Navigator navigator;
    private final LichessModel model;
    private final LichessBoardView boardView;
    private final Clock clock;
    private int selected = -1;
    private int feedback = LichessModel.MOVE_CORRECT;
    private int feedbackAt;
    private boolean dirty;

    private final TftTouchShield tft;

    public ChallengeView(TftTouchShield tft, Navigator navigator, LichessModel model) {
        this(tft, navigator, model, MCU.getClock());
    }

    public ChallengeView(TftTouchShield tft, Navigator navigator, LichessModel model, Clock clock) {
        this.tft = tft;
        this.navigator = navigator;
        this.model = model;
        boardView = new LichessBoardView(model);
        this.clock = clock;
    }

    @Override
    public void enter() {
        model.resetPuzzle();
        boardView.reset();
        selected = -1;
        feedback = LichessModel.MOVE_CORRECT;
        feedbackAt = 0;
        dirty = true;
    }

    @Override
    public void render() {
        if (feedback != LichessModel.MOVE_CORRECT && clock.millis() - feedbackAt > FEEDBACK_MILLIS) {
            feedback = LichessModel.MOVE_CORRECT;
            dirty = true;
        }
        if (dirty) {
            boardView.draw(tft, selected, feedback);
            dirty = false;
        }
    }

    @Override
    public void touch(int x, int y) {
        if (boardView.isMenuTouch(x, y)) {
            navigator.show(LichessViews.MENU);
            return;
        }
        int square = boardView.squareAt(x, y);
        if (square < 0) {
            return;
        }
        if (selected < 0) {
            if (model.board().pieceAt(square) * model.board().playerColor() > 0) {
                selected = square;
                dirty = true;
            }
            return;
        }
        if (selected == square) {
            selected = -1;
            dirty = true;
            return;
        }
        if (model.board().pieceAt(square) * model.board().playerColor() > 0) {
            selected = square;
            dirty = true;
            return;
        }
        feedback = model.play(selected, square);
        selected = -1;
        feedbackAt = clock.millis();
        dirty = true;
        if (feedback == LichessModel.MOVE_SOLVED) {
            navigator.show(LichessViews.WIN);
        }
    }
}
