package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;
import io.github.jabrena.juno.hardware.serial.Serial;

/** Exercises the static external memory intrinsic surface without exposing a runtime service object. */
@Board(ArduinoNanoEsp32Board.class)
public final class ExternalMemoryApi {
    private ExternalMemoryApi() {
    }

    public static void main(String[] args) {
        int handle = ExternalMemory.allocate(64);
        Serial.println(handle >= 0);
        if (handle >= 0) {
            byte[] data = new byte[4];
            data[0] = 1;
            data[1] = 2;
            data[2] = 3;
            data[3] = 4;
            Serial.println(ExternalMemory.write(handle, 0, data, 0, data.length));
            Serial.println(ExternalMemory.readByte(handle, 2));
            Serial.println(ExternalMemory.release(handle));
        }
        short[] table = ExternalMemory.newShortArray(1024);
        if (table != null) {
            table[1023] = 7;
            Serial.println(table[1023] + table.length);
        }
    }
}
