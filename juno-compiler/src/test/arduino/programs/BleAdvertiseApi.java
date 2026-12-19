package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.BluetoothLe;

/** Bluetooth LE advertiser API on every ESP32 board: both BLE library builds must take the raw manufacturer data. */
@Board({ArduinoNanoEsp32Board.class, AiThinkerEsp32CamBoard.class, M5StackCardputerBoard.class,
        M5StackChainCaptainBoard.class, LilygoTDisplayS3Board.class})
public final class BleAdvertiseApi {
    public static void main(String[] args) {
        BluetoothLe bluetooth = MCU.getBluetoothLe();
        byte[] data = new byte[BluetoothLe.ADVERTISEMENT_CAPACITY];
        data[0] = (byte) 0xF0;
        data[1] = (byte) 0xFF;
        bluetooth.advertise(data, data.length);
        bluetooth.stopAdvertising();
    }
}
