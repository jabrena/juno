package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR3Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

/** String literals, concat operands, null conversion, and supported String.valueOf overloads. */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class StringSemantics {
    private StringSemantics() {
    }

    public static void main(String[] args) {
        boolean active = true;
        int count = -12;
        long total = 123456789L;
        float ratio = 1.5f;
        double precise = 2.5;
        char marker = '!';
        String absent = null;

        Serial.println("active=" + active + ", count=" + count);
        Serial.println("total=" + total + ", ratio=" + ratio);
        Serial.println("precise=" + precise + ", marker=" + marker);
        Serial.println("absent=" + absent);
        Serial.println("int=" + String.valueOf(count));
        Serial.println("double=" + String.valueOf(precise));
    }
}
