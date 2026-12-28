package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.BoardModel;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Microphone;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("CoreP4X onboard services")
class CoreP4xServicesTest {
    private final Microphone[] boardMicrophones = NativeStereoMicrophone.microphones();
    private final MultiTouchScreen boardTouchScreen = NativeTouchScreen.touchScreen();

    @AfterEach
    void restoreTheBoard() {
        NativeStereoMicrophone.setMicrophones(boardMicrophones);
        NativeTouchScreen.setTouchScreen(boardTouchScreen);
        NativeBoardModel.setBoardModel(BoardModel.UNO_R4_WIFI);
    }

    @Test
    @DisplayName("has a left and a right microphone, the same ones on every call")
    void shouldHandOutTwoMicrophones() {
        NativeBoardModel.setBoardModel(BoardModel.M5_CORE_P4X);

        assertThat(MCU.getMicrophones()).hasSize(2).doesNotHaveDuplicates().isSameAs(MCU.getMicrophones());
    }

    @Test
    @DisplayName("lets a test replace the microphones and the touch panel")
    void shouldHandOutReplacements() {
        NativeBoardModel.setBoardModel(BoardModel.M5_CORE_P4X);
        Microphone[] microphones = {mock(Microphone.class), mock(Microphone.class)};
        MultiTouchScreen touchScreen = mock(MultiTouchScreen.class);

        NativeStereoMicrophone.setMicrophones(microphones);
        NativeTouchScreen.setTouchScreen(touchScreen);

        assertThat(MCU.getMicrophones()).isSameAs(microphones);
        assertThat(MCU.getTouchScreen()).isSameAs(touchScreen);
    }

    @Test
    @DisplayName("reports no finger before the first sample")
    void shouldReportNoFingerAtFirst() {
        assertThat(boardTouchScreen.touchCount()).isZero();
        assertThat(boardTouchScreen.touchX(0)).isEqualTo(-1);
        assertThat(boardTouchScreen.touchY(-1)).isEqualTo(-1);
    }
}
