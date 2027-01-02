package io.github.jabrena.juno.hardware;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.ai.LanguageModel;
import io.github.jabrena.juno.hardware.audio.Audio;
import io.github.jabrena.juno.hardware.audio.Microphone;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.device.camera.Camera;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;
import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;
import io.github.jabrena.juno.hardware.hid.Mouse;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.internal.JlmLanguageModel;
import io.github.jabrena.juno.hardware.internal.NativeAccelerometer;
import io.github.jabrena.juno.hardware.internal.NativeAudio;
import io.github.jabrena.juno.hardware.internal.NativeBattery;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothHidHost;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothKeyboard;
import io.github.jabrena.juno.hardware.internal.NativeBluetoothLe;
import io.github.jabrena.juno.hardware.internal.NativeBoardMemory;
import io.github.jabrena.juno.hardware.internal.NativeBoardModel;
import io.github.jabrena.juno.hardware.internal.NativeButton;
import io.github.jabrena.juno.hardware.internal.NativeCamera;
import io.github.jabrena.juno.hardware.internal.NativeClock;
import io.github.jabrena.juno.hardware.internal.NativeDecisionModel;
import io.github.jabrena.juno.hardware.internal.NativeDisplay;
import io.github.jabrena.juno.hardware.internal.NativeGpio;
import io.github.jabrena.juno.hardware.internal.NativeGyroscope;
import io.github.jabrena.juno.hardware.internal.NativeI2c;
import io.github.jabrena.juno.hardware.internal.NativeKeyboard;
import io.github.jabrena.juno.hardware.internal.NativeLedMatrix;
import io.github.jabrena.juno.hardware.internal.NativeMicrophone;
import io.github.jabrena.juno.hardware.internal.NativeMouse;
import io.github.jabrena.juno.hardware.internal.NativeOnboardSdCard;
import io.github.jabrena.juno.hardware.internal.NativeOta;
import io.github.jabrena.juno.hardware.internal.NativeReboot;
import io.github.jabrena.juno.hardware.internal.NativeRtc;
import io.github.jabrena.juno.hardware.internal.NativeSecretStore;
import io.github.jabrena.juno.hardware.internal.NativeSpi;
import io.github.jabrena.juno.hardware.internal.NativeStereoMicrophone;
import io.github.jabrena.juno.hardware.internal.NativeTouchScreen;
import io.github.jabrena.juno.hardware.internal.NativeWifi;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;
import io.github.jabrena.juno.hardware.memory.BoardMemory;
import io.github.jabrena.juno.hardware.net.BluetoothLe;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.ota.Ota;
import io.github.jabrena.juno.hardware.power.Battery;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.spi.Spi;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.hardware.time.Rtc;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;
import io.github.jabrena.juno.robotics.Accelerometer;
import io.github.jabrena.juno.robotics.Gyroscope;
import io.github.jabrena.juno.util.Delay;

/**
 * The selected board's onboard services. {@code @Board} or the build's board option chooses the target; reachable
 * getters that the declared boards cannot provide fail at compile time. Each getter returns a shared service and
 * allocates nothing per call. Get services once at startup and pass their interfaces to application objects so tests
 * can substitute mocks. {@link #reboot(int)} is the one action: it restarts the board.
 *
 * @since 0.1.0
 */
public final class MCU {
    private MCU() {
    }

    /** The selected board's pins. */
    public static Gpio getGpio() {
        return NativeGpio.gpio();
    }

    /** The selected board's primary I2C bus. */
    public static I2c getI2c() {
        return NativeI2c.i2c();
    }

    /** The selected board's primary SPI bus. */
    public static Spi getSpi() {
        return NativeSpi.spi();
    }

    /** The selected board acting as a USB HID mouse. */
    public static Mouse getMouse() {
        return NativeMouse.mouse();
    }

    /**
     * The selected board acting as a Bluetooth LE HID keyboard; only the ESP32 boards have one.
     *
     * @return the board's Bluetooth keyboard
     */
    public static BluetoothKeyboard getBluetoothKeyboard() {
        return NativeBluetoothKeyboard.bluetoothKeyboard();
    }

    /**
     * The selected board as the host of a Bluetooth LE input device, such as a joystick. The UNO Q has one; the CoreP4X
     * gets its own from its add-on,
     * {@link io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6#getBluetoothHidHost()}.
     *
     * @return the board's input-device host
     */
    public static BluetoothHidHost getBluetoothHidHost() {
        return NativeBluetoothHidHost.bluetoothHidHost();
    }

    /**
     * The selected board's over-the-air firmware updater; only the LILYGO T-Display-S3, the M5Stack Cardputer, the M5Stack
     * Chain Captain, the CoreP4X and the Portenta H7 have one.
     *
     * @return the board's OTA updater
     */
    public static Ota getOta() {
        return NativeOta.ota();
    }

    /** The selected board's onboard Wi-Fi service. */
    public static Wifi getWifi() {
        return NativeWifi.wifi();
    }

    /** The selected board's Bluetooth LE service. */
    public static BluetoothLe getBluetoothLe() {
        return NativeBluetoothLe.bluetoothLe();
    }

    /** The selected board's monotonic clock. */
    public static Clock getClock() {
        return NativeClock.clock();
    }

    /** Which board the program was compiled for. */
    public static BoardModel getBoardModel() {
        return NativeBoardModel.boardModel();
    }

    /** Juno's arena usage and the program's flash footprint on the selected board. */
    public static BoardMemory getBoardMemory() {
        return NativeBoardMemory.boardMemory();
    }

    /** The selected board's onboard camera. */
    public static Camera getCamera() {
        return NativeCamera.camera();
    }

    /** The board's JLM1 language-model engine, which runs a model from PSRAM. */
    public static LanguageModel getLanguageModel() {
        return JlmLanguageModel.languageModel();
    }

    /** The board's embedded decision-model engine. */
    public static DecisionModel getDecisionModel() {
        return NativeDecisionModel.decisionModel();
    }

    /** The card in the selected board's onboard SD socket. */
    public static SdCard getSdCard() {
        return NativeOnboardSdCard.sdCard();
    }

    /**
     * The selected board's display: the Cardputer's or the T-Display-S3's panel, or the LED matrix on the UNO R4 WiFi as a
     * monochrome 12x8 {@link Display}. The board is asked here, so only the chosen display is linked.
     */
    public static Display getDisplay() {
        return switch (getBoardModel()) {
            case UNO_R4_WIFI, UNO_Q -> NativeLedMatrix.display();
            default -> NativeDisplay.display();
        };
    }

    /**
     * The selected board's touch panel, in the same coordinates as {@link #getDisplay()}: the CoreP4X's, which reports
     * several fingers at once. Programs for a board without one are rejected when they are built.
     */
    public static MultiTouchScreen getTouchScreen() {
        return NativeTouchScreen.touchScreen();
    }

    /**
     * The selected board's own push buttons, in the board's order (the LILYGO T-Display-S3: BOOT, then KEY), or an
     * empty array on a board without any. The array and its buttons are created once; every call returns the same one.
     */
    public static Button[] getButtons() {
        return NativeButton.buttons();
    }

    /** The selected board's onboard keyboard. */
    public static Keyboard getKeyboard() {
        return NativeKeyboard.keyboard();
    }

    /** The selected board's onboard speaker. */
    public static Audio getAudio() {
        return NativeAudio.audio();
    }

    /**
     * The selected board's onboard microphones: the only one at index 0, or on a board with two, the left one at index
     * 0 and the right one at index 1. The array and its microphones are created once; every call returns the same one.
     */
    public static Microphone[] getMicrophones() {
        return switch (getBoardModel()) {
            case M5_CORE_P4X -> NativeStereoMicrophone.microphones();
            default -> NativeMicrophone.microphones();
        };
    }

    /**
     * The selected board's onboard accelerometer: the Chain Captain's BMI270 or the CoreP4X's
     * LSM6DS3TR-C, in the board's frame. It is also a
     * {@link io.github.jabrena.juno.robotics.SampleProvider} of X, Y and Z acceleration in metres per second squared.
     * Programs for a board without one are rejected when they are built.
     */
    public static Accelerometer getAccelerometer() {
        return NativeAccelerometer.accelerometer();
    }

    /**
     * The selected board's onboard gyroscope: the Chain Captain's BMI270 or the CoreP4X's LSM6DS3TR-C, whose heading
     * integrates the rotation about the board's vertical axis. Programs for a board without one are rejected when they are built.
     */
    public static Gyroscope getGyroscope() {
        return NativeGyroscope.gyroscope();
    }

    /**
     * The selected board's battery-backed real-time clock: an RX8130 on the Chain Captain and the CoreP4X.
     * Programs for a board without one are rejected when they are built.
     */
    public static Rtc getRtc() {
        return NativeRtc.rtc();
    }

    /** The selected board's onboard battery monitor. */
    public static Battery getBattery() {
        return NativeBattery.battery();
    }

    /**
     * The selected board's store of named secrets, which is whatever that board actually has: the Portenta H7's NXP
     * SE050C2, the ESP32-family boards' own non-volatile storage (also the UNO R4 WiFi's ESP32-S3 coprocessor's), the
     * Pico 2 W's slots behind Juno's TrustZone secure firmware, or the UNO R3's on-chip EEPROM, the weakest of them.
     * Secrets are read by name; no slot numbers are chosen. Programs for a board without a store are rejected when they
     * are built.
     */
    public static SecretStore getSecretStore() {
        return NativeSecretStore.secretStore();
    }

    /**
     * Restarts the board after {@code millis} milliseconds, as its reset button does: the program starts again from
     * {@code main}, and only what it stored, such as in {@link #getSecretStore()}, is kept. The other threads run
     * during the wait, so an HTTP response being sent can reach its client. On the board this method does not return.
     *
     * <p>It restarts the microcontroller only. A radio with a processor of its own, such as the UNO R4 WiFi's, can
     * keep the state it had.
     */
    public static void reboot(int millis) {
        if (millis < 0) {
            throw new IllegalArgumentException("millis must not be negative");
        }
        Delay.millis(millis);
        NativeReboot.reboot();
    }
}
