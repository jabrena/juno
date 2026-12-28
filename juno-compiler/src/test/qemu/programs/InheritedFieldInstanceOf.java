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
 * instanceof on final subclasses that inherit their only field from a plain superclass: the subclass's type id word
 * must not share offset 0 with the inherited field, or the constructor's store overwrites the tag.
 */
@Board({ArduinoUnoR3Board.class, ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class,
        RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class InheritedFieldInstanceOf {
    static class Shape {
        int sides;
    }

    static final class Square extends Shape {
        Square(int extra) {
            sides = 4 + extra;
        }
    }

    static final class Triangle extends Shape {
        Triangle(int extra) {
            sides = 3 + extra;
        }
    }

    static int describe(Shape value) {
        if (value instanceof Square square) {
            return 400 + square.sides;
        }
        if (value instanceof Triangle triangle) {
            return 300 + triangle.sides;
        }
        return value == null ? -1 : value.sides;
    }

    public static void main(String[] args) {
        Shape plain = new Shape();
        plain.sides = 7;
        Shape[] shapes = {new Square(1), new Triangle(2), plain, null};
        for (Shape shape : shapes) {
            Serial.println(describe(shape) + " " + (shape instanceof Square) + " " + (shape instanceof Triangle));
        }
    }
}
