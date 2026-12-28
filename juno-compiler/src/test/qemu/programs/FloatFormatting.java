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
 * float and double to text through string concatenation and String.valueOf: NaN, the infinities, signed zero, and
 * values outside [10^-3, 10^7) in Java's scientific notation. Juno prints fixed precision, not Java's shortest
 * round-trip digits, so every value here has at most 7 significant digits and prints the same on both. The values sit
 * in non-final statics, so javac cannot fold the concatenations into constants.
 */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class FloatFormatting {
    static double zero = 0.0;
    static double big = 1.0e10;
    static double small = 1.5e-5;
    static double huge = 1.0e300;
    static double tiny = 2.5e-300;
    static double edge = 1.0e7;
    static double belowEdge = 9999999.5;
    static double thousandth = 1.234567e-4;
    static double plain = 123.25;
    static float singleBig = 1.0e10f;
    static float singleSmall = 3.0e-5f;

    public static void main(String[] args) {
        Serial.println("nan " + zero / zero);
        Serial.println("inf " + 1.0 / zero + " " + -1.0 / zero);
        Serial.println("zero " + zero + " " + -zero);
        Serial.println("big " + big + " " + -big);
        Serial.println("small " + small + " " + thousandth);
        Serial.println("extremes " + huge + " " + tiny);
        Serial.println("edge " + edge + " " + belowEdge);
        Serial.println("plain " + plain + " " + plain / 1000.0);
        Serial.println("float " + singleBig + " " + singleSmall + " " + (float) (zero / zero) + " " + (float) (-1.0 / zero));
        Serial.println(String.valueOf(big * big));
        Serial.println(String.valueOf(-1.0 / zero));
    }
}
