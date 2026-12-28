package demo;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.audio.Microphone;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.touch.MultiTouchScreen;

/** The M5Stack CoreP4X's onboard hardware in one program, so its runtime parts are compiled and linked together. */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xApi {
    private static final short[] LEFT = new short[256];
    private static final short[] RIGHT = new short[256];

    public static void main(String[] args) {
        Serial.begin(115200);
        Display display = MCU.getDisplay();
        display.fillScreen(Display.BLACK);

        MultiTouchScreen touch = MCU.getTouchScreen();
        if (touch.readTouch()) {
            for (int finger = 0; finger < touch.touchCount(); finger++) {
                display.fillRect(touch.touchX(finger), touch.touchY(finger), 4, 4, Display.RED);
            }
        }

        Microphone[] microphones = MCU.getMicrophones();
        microphones[0].record(LEFT, LEFT.length, 8000);
        microphones[1].record(RIGHT, RIGHT.length, 8000);
        while (microphones[0].isRecording() || microphones[1].isRecording()) {
            Thread.yield();
        }
        microphones[0].end();
        microphones[1].end();
        MCU.getAudio().play(LEFT, LEFT.length, 8000);

        Serial.println(MCU.getBattery().levelPercent());
        Serial.println(MCU.getAccelerometer().getZAccel());
        Serial.println(MCU.getGyroscope().getAngle());
        Serial.println(MCU.getRtc().now().toString());
        Serial.println(MCU.getSdCard().begin());
        Serial.println(MCU.getSecretStore().read("wifi.ssid", new byte[64]));
    }
}
