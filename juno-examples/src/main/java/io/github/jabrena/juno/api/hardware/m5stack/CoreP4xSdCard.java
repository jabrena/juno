package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;

/**
 * Checks the card in the CoreP4X's microSD socket through {@link MCU#getSdCard()}: writes a file of its own, reads it back,
 * appends to it and removes it, printing one line per step. Nothing else on the card is touched.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xSdCard {
    private static final String PATH = "/junotest.txt";
    private static final byte[] TEXT = {'J', 'u', 'n', 'o'};

    private CoreP4xSdCard() {
    }

    /** Runs the check every five seconds. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        SdCard card = MCU.getSdCard();
        while (true) {
            if (card.begin()) {
                Serial.print("card KiB ");
                Serial.println(card.totalKiB());
                check(card);
            } else {
                Serial.println("no card in the socket");
            }
            Delay.millis(5000);
        }
    }

    private static void check(SdCard card) {
        step("write", card.writeBytes(PATH, TEXT, TEXT.length) && card.size(PATH) == TEXT.length);
        step("read", matches(card));
        step("append", card.appendLine(PATH, "!") && card.size(PATH) > TEXT.length);
        step("remove", card.remove(PATH) && !card.exists(PATH));
    }

    private static boolean matches(SdCard card) {
        try (InputStream file = card.open(PATH)) {
            for (int index = 0; index < TEXT.length; index++) {
                if (file.read() != TEXT[index]) {
                    return false;
                }
            }
            return file.read() == -1;
        } catch (IOException failure) {
            return false;
        }
    }

    private static void step(String name, boolean passed) {
        Serial.print(name);
        Serial.println(passed ? " OK" : " FAILED");
    }
}
