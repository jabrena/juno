package io.github.jabrena.juno.api.hardware.memory;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.memory.BoardMemory;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Stores a caller-owned UTF-8 payload in external memory while keeping the Java heap buffer small and reusable. Runs on
 * boards with Juno's explicit external-memory support: the Nano ESP32, AI Thinker ESP32-CAM, Lilygo T-Display-S3,
 * M5Stack Chain Captain, M5Stack CoreP4X and Portenta H7. Each second it reports the payload and {@code BoardMemory}'s
 * external-memory figures: the free bytes while the payload was held and after it was released.
 *
 * @since 0.3.0
 */
@Board({ArduinoNanoEsp32Board.class, AiThinkerEsp32CamBoard.class, LilygoTDisplayS3Board.class, ArduinoPortentaH7Board.class,
        M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class ExternalMemoryPayload {
    private static final int PAYLOAD_SIZE = 8192;
    private static final int CHUNK_SIZE = 128;
    private static final byte[] CHUNK = new byte[CHUNK_SIZE];
    private static final byte[] UTF8_PATTERN = {74, 117, 110, 111, 32, 80, 83, 82, 65, 77, 32, -49, -128};

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        int handle = ExternalMemory.allocate(PAYLOAD_SIZE);
        if (handle < 0) {
            Serial.print("PSRAM allocation failed: ");
            Serial.println(handle);
            return;
        }

        BoardMemory memory = MCU.getBoardMemory();
        boolean success = fillPayload(handle);
        int freeWhileHeld = memory.externalFreeBytes();
        ExternalMemory.release(handle);
        while (true) {
            Serial.print("PSRAM payload bytes: ");
            Serial.println(success ? PAYLOAD_SIZE : -1);
            Serial.print("External capacity: ");
            Serial.println(memory.externalCapacityBytes());
            Serial.print("External free (held / released): ");
            Serial.print(freeWhileHeld);
            Serial.print(" / ");
            Serial.println(memory.externalFreeBytes());
            Serial.print("External largest block: ");
            Serial.println(memory.externalLargestFreeBlockBytes());
            Delay.millis(1000);
        }
    }

    private static boolean fillPayload(int handle) {
        for (int offset = 0; offset < PAYLOAD_SIZE; offset = offset + CHUNK_SIZE) {
            for (int index = 0; index < CHUNK_SIZE; index = index + 1) {
                CHUNK[index] = UTF8_PATTERN[(offset + index) % UTF8_PATTERN.length];
            }
            if (ExternalMemory.write(handle, offset, CHUNK, 0, CHUNK_SIZE) != CHUNK_SIZE) {
                return false;
            }
        }
        return true;
    }
}
