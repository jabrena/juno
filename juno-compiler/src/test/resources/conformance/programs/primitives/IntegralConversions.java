package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR3Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

/** Integral widening, narrowing, promotion, and cast behavior. */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class IntegralConversions {
    private IntegralConversions() {
    }

    public static void main(String[] args) {
        byte byteValue = (byte) 200;
        short shortValue = (short) 40000;
        char charValue = (char) 65535;
        Serial.println(byteValue);
        Serial.println(shortValue);
        Serial.println((int) charValue);
        Serial.println((byte) (byteValue + 100));
        Serial.println((short) (shortValue * 3));
        Serial.println((char) (charValue + 2));
        long longValue = 0x7fff_ffffL;
        Serial.println((int) longValue);
        Serial.println((long) Integer.MIN_VALUE);
        Serial.println((int) (longValue + 0x1_0000_0000L));
    }
}
