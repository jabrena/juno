package io.github.jabrena.juno.language;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Demonstrates arithmetic, assignment, comparison, logical, bitwise, shift, and unary operators.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, M5StackCardputerBoard.class, RaspberryPico2WifiBoard.class,
        AiThinkerEsp32CamBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class Operators {
    private final int left = 12;
    private final int right = 5;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);

        Operators operators = new Operators();

        Serial.println("Using operators demo");

        operators.arithmetic();
        operators.assignment();
        operators.comparison();
        operators.logical();
        operators.bitwise();
        operators.shifts();
        operators.unary();
    }

    private void arithmetic() {
        Serial.println("Arithmetic operators");
        Serial.println("12 + 5 = " + (left + right));
        Serial.println("12 - 5 = " + (left - right));
        Serial.println("12 * 5 = " + (left * right));
        Serial.println("12 / 5 = " + (left / right));
        Serial.println("12 % 5 = " + (left % right));
    }

    private void assignment() {
        Serial.println("Assignment operators");
        int result = left;
        result += right;
        Serial.println("result += 5: " + result);
        result *= 2;
        Serial.println("result *= 2: " + result);
    }

    private void comparison() {
        Serial.println("Comparison operators");
        Serial.println("12 == 5: " + (left == right));
        Serial.println("12 != 5: " + (left != right));
        Serial.println("12 < 5: " + (left < right));
        Serial.println("12 >= 5: " + (left >= right));
    }

    private void logical() {
        boolean positive = left > 0;
        boolean singleDigit = right < 10;
        Serial.println("Logical operators");
        Serial.println("positive && singleDigit: " + (positive && singleDigit));
        Serial.println("positive || singleDigit: " + (positive || singleDigit));
        Serial.println("!positive: " + (!positive));
    }

    private void bitwise() {
        Serial.println("Bitwise operators");
        Serial.println("12 & 5 = " + (left & right));
        Serial.println("12 | 5 = " + (left | right));
        Serial.println("12 ^ 5 = " + (left ^ right));
    }

    private void shifts() {
        Serial.println("Shift operators");
        Serial.println("12 << 2 = " + (left << 2));
        Serial.println("12 >> 1 = " + (left >> 1));
        Serial.println("-16 >>> 2 = " + (-16 >>> 2));
    }

    private void unary() {
        Serial.println("Unary operators");
        int value = left;
        value++;
        Serial.println("12++ = " + value);
        value--;
        Serial.println("13-- = " + value);
        Serial.println("-12 = " + (-left));
    }
}
