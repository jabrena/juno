package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.hid.BluetoothKeyboard;

/** Bluetooth LE HID keyboard API on the ESP32 boards' Bluedroid and NimBLE builds. */
@Board({ArduinoNanoEsp32Board.class, AiThinkerEsp32CamBoard.class, M5StackCardputerBoard.class,
        LilygoTDisplayS3Board.class})
public final class BluetoothKeyboardApi {
    public static void main(String[] args) {
        BluetoothKeyboard keyboard = MCU.getBluetoothKeyboard();
        keyboard.begin("Juno Keys");
        if (keyboard.isConnected()) {
            keyboard.write('a');
            keyboard.press(BluetoothKeyboard.LEFT_SHIFT);
            keyboard.write(BluetoothKeyboard.RIGHT_ARROW);
            keyboard.release(BluetoothKeyboard.LEFT_SHIFT);
            keyboard.releaseAll();
            keyboard.unpair();
        }
    }
}
