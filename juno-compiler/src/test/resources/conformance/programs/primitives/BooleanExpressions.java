package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR3Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

/** Boolean operators, short-circuit evaluation, comparisons, and conditional expressions. */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class BooleanExpressions {
    private BooleanExpressions() {
    }

    public static void main(String[] args) {
        boolean left = true;
        boolean right = false;
        Serial.println(left && !right);
        Serial.println(left || right);
        Serial.println(3 < 4);
        Serial.println(3 >= 4);
        Serial.println(3 == 3);
        Serial.println(3 != 4);
        Serial.println(left ? 42 : 0);
        Serial.println(right ? 0 : 42);
    }
}
