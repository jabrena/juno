package demo;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.ota.Ota;

/** Over-the-air firmware update API on the ESP32 boards with two application slots. */
@Board({LilygoTDisplayS3Board.class, M5StackCardputerBoard.class, M5StackCoreP4xBoard.class})
public final class OtaApi {
    public static void main(String[] args) {
        Ota ota = MCU.getOta();
        byte[] image = new byte[16];
        if (ota.isPendingVerify()) {
            ota.confirm();
        }
        if (ota.runningSlot() < 0) {
            ota.rollback();
        }
        if (ota.begin(image.length) == Ota.OK && ota.write(image, image.length) == image.length
                && ota.end("00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff") == Ota.OK) {
            ota.restart();
        }
        ota.abort();
    }
}
