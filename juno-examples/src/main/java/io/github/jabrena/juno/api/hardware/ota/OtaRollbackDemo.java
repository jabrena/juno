package io.github.jabrena.juno.api.hardware.ota;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.ota.Ota;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * A firmware that never confirms itself: installed over the air by {@link OtaFirmwareUpdate} (serve it as
 * {@code firmware.bin} with a newer version in {@code firmware.json}), it reports that it is pending and restarts after
 * ten seconds, and the bootloader then boots the previous image again. Flashed over USB it is not pending, so it only
 * reports and waits.
 *
 * @since 0.3.0
 */
@Board({LilygoTDisplayS3Board.class, M5StackCardputerBoard.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class OtaRollbackDemo {
    private static final Ota OTA = MCU.getOta();

    private OtaRollbackDemo() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        boolean pending = OTA.isPendingVerify();
        for (int second = 10; second > 0; second--) {
            Serial.print("ota rollback demo slot=");
            Serial.print(OTA.runningSlot());
            Serial.println(pending ? " pending, not confirming" : " not pending");
            Delay.millis(1000);
        }
        if (pending) {
            Serial.println("ota rollback demo: restarting unconfirmed");
            Delay.millis(500);
            OTA.restart();
        }
    }
}
