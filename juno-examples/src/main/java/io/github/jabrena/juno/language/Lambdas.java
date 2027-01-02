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

/**
 * Non-capturing/capturing block lambdas and bound method references.
 *
 * @since 0.1.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoNanoEsp32Board.class,
        ArduinoPortentaH7Board.class, M5StackCardputerBoard.class, RaspberryPico2WifiBoard.class,
        AiThinkerEsp32CamBoard.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class Lambdas {

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);

        Lambdas lambdas = new Lambdas();

        IntOperation square = value -> {
            return value * value;
        };

        int capturedAmount = 2;
        IntOperation captured = value -> {
            return value + capturedAmount;
        };

        IntOperation instanceReference = lambdas::twice;
        Offset offset = new Offset(3);
        IntOperation boundReference = offset::add;

        int result = lambdas.apply(square, 2)
                + lambdas.apply(captured, 1)
                + lambdas.apply(instanceReference, 2)
                + lambdas.apply(boundReference, 3);

        Runnable printResult = () -> {
            Serial.println("Lambda result: " + result);
        };
        printResult.run();
    }

    @FunctionalInterface
    interface IntOperation {
        int apply(int value);
    }

    static final class Offset {
        private final int amount;

        Offset(int amount) {
            this.amount = amount;
        }

        int add(int value) {
            return value + amount;
        }
    }

    private int twice(int value) {
        return value * 2;
    }

    private int apply(IntOperation operation, int value) {
        return operation.apply(value);
    }
}
