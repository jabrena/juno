package demo;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR3Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;

/** javac's StringConcatFactory bootstrap across every supported operand kind, compared with OpenJDK. */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, M5StackCoreP4xBoard.class})
public class StringConcat {

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);

        boolean active = true;
        int count = -12;
        long total = 123456789L;
        float ratio = 1.5f;
        double precise = 2.5;
        double zero = 0.0;
        char marker = '!';
        String state = null;

        Serial.println("active=" + active);
        Serial.println("count=" + count);
        Serial.println("total=" + total);
        Serial.println("ratio=" + ratio);
        Serial.println("precise=" + precise);
        Serial.println("" + zero + zero + zero + zero + zero + zero + zero + zero);
        Serial.println("marker=" + marker);
        Serial.println("state=" + state);
    }
}
