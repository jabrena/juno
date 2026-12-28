package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR3Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

/**
 * Exception kinds and their causes: an integer division by zero the target raises itself, an array index failure
 * caught by a superclass in the caller, plus unchecked and checked exceptions thrown by the program. Juno panics on
 * an implicit bounds failure by design, so the index failure is thrown explicitly before the access.
 */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class ExceptionCauses {
    static final class ProbeException extends RuntimeException {
        ProbeException(String message) {
            super(message);
        }
    }

    static final class ProbeCheckedException extends Exception {
        ProbeCheckedException(String message) {
            super(message);
        }
    }

    private ExceptionCauses() {
    }

    static int divide(int numerator, int denominator) {
        return numerator / denominator;
    }

    static int readAt(int[] values, int index) {
        if (index < 0 || index >= values.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        return values[index];
    }

    static void mayFail(int code) throws ProbeCheckedException {
        if (code < 0) {
            throw new ProbeCheckedException("checked " + code);
        }
    }

    public static void main(String[] args) {
        int[] values = {5, 6, 7};
        try {
            Serial.println(divide(9, 3));
            Serial.println(divide(1, 0));
            Serial.println("unreachable");
        } catch (ArithmeticException exception) {
            Serial.println("caught arithmetic");
        }
        try {
            Serial.println(readAt(values, 2));
            Serial.println(readAt(values, 3));
        } catch (IndexOutOfBoundsException exception) {
            Serial.println("caught index as superclass");
        }
        try {
            throw new ProbeException("probe");
        } catch (RuntimeException exception) {
            Serial.println("caught runtime");
        }
        try {
            mayFail(-2);
            Serial.println("unreachable");
        } catch (ProbeCheckedException exception) {
            Serial.println(exception.getMessage());
        }
        Serial.println("done");
    }
}
