package io.github.jabrena.juno.api.hardware.device.sd;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.carrier.NanoConnectorCarrier;
import io.github.jabrena.juno.hardware.device.sd.DataLoggerShield;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;

/**
 * Exercises every {@link SdCard} file operation end to end: creates a file by appending its first
 * line, appends a second line, reads the whole file back, deletes it, then confirms the deletion —
 * each step reported over USB serial so the behavior can be checked remotely with a serial monitor
 * instead of pulling the card to inspect it by hand.
 *
 * <p>On an UNO R4 WiFi or UNO Q, put the card in a {@link DataLoggerShield}, which selects it on D10; the slot of a
 * TFT Touch Shield is wired the same way. On a Nano ESP32, plug it into a {@link NanoConnectorCarrier}, whose microSD
 * slot selects the card on D4. Upload, then watch the result:
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.device.sd.SdFileOperations -Djuno.board=arduino-nano-esp32
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-nano-esp32 -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class})
public final class SdFileOperations {
    private static final String PATH = "juno-sd-demo.txt";
    private static final SdCard SD_CARD = sdCard();

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);

        Serial.println("SD card ready");

        SD_CARD.remove(PATH); // start from a clean slate on every run
        report("exists before create", SD_CARD.exists(PATH));

        report("create (append line 1)", SD_CARD.appendLine(PATH, "line 1"));
        report("append line 2", SD_CARD.appendLine(PATH, "line 2"));
        report("exists after append", SD_CARD.exists(PATH));

        Serial.println("reading back:");
        readBack();

        report("remove", SD_CARD.remove(PATH));
        report("exists after remove", SD_CARD.exists(PATH));

        Serial.println("done");
        while (true) {
            Delay.millis(1000);
        }
    }

    /** The Data Logger Shield's card on the UNO boards; of the boards above, only the Nano ESP32 is neither. */
    private static SdCard sdCard() {
        return switch (MCU.getBoardModel()) {
            case UNO_R4_WIFI, UNO_Q -> new DataLoggerShield().getSdCard();
            default -> new NanoConnectorCarrier(MCU.getGpio()).getSdCard();
        };
    }

    private static void report(String label, boolean value) {
        Serial.print(label);
        Serial.print(": ");
        Serial.println(value ? "true" : "false");
    }

    private static void readBack() throws IOException {
        try (InputStream file = SD_CARD.open(PATH)) {
            if (file == null) {
                Serial.println("  (could not open)");
                return;
            }
            StringBuilder line = new StringBuilder(32);
            while (true) {
                int value = file.read();
                if (value == -1) {
                    break;
                }
                char next = (char) value;
                if (next == '\n') {
                    Serial.print("  ");
                    Serial.println(line.toString());
                    line = new StringBuilder(32);
                } else if (next != '\r') {
                    line.append(next);
                }
            }
        }
    }
}
