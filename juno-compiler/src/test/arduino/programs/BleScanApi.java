package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.BluetoothLe;

/** Bluetooth LE device scan API, on every board with a BLE central: each core's adapter must provide the scan. */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class, ArduinoNanoEsp32Board.class,
        AiThinkerEsp32CamBoard.class, M5StackCardputerBoard.class, M5StackChainCaptainBoard.class,
        LilygoTDisplayS3Board.class, RaspberryPico2WifiBoard.class})
public final class BleScanApi {
    public static void main(String[] args) {
        BluetoothLe bluetooth = MCU.getBluetoothLe();
        byte[] address = new byte[BluetoothLe.ADDRESS_LENGTH];
        byte[] name = new byte[32];
        int count = bluetooth.scan(1000);
        for (int i = 0; i < count; i++) {
            bluetooth.scannedAddress(i, address);
            bluetooth.scannedName(i, name);
            bluetooth.scannedRssi(i);
            bluetooth.scannedManufacturerData(i, name);
        }
        bluetooth.disconnect();
    }
}
