package demo;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

import java.io.IOException;
import java.io.InputStream;

/**
 * A program's own InputStream classes, called through InputStream: their methods, the bodies InputStream gives the
 * methods they do not implement, super calls, exceptions and try-with-resources.
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoPortentaH7Board.class, RaspberryPico2WifiBoard.class,
        ArduinoNanoEsp32Board.class, M5StackCoreP4xBoard.class})
public final class ProgramInputStreams {
    /** Implements read() alone. */
    static class Text extends InputStream {
        private final String text;
        private int position;

        Text(String text) {
            this.text = text;
        }

        @Override
        public int read() throws IOException {
            return position < text.length() ? text.charAt(position++) : -1;
        }
    }

    /** Overrides every method, and calls the inherited ones. */
    static final class Counted extends InputStream {
        private int next;
        private final int end;

        Counted(int end) {
            this.end = end;
        }

        @Override
        public int read() {
            return next < end ? next++ : -1;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            return super.read(buffer, offset, Math.min(length, 3));
        }

        @Override
        public int available() throws IOException {
            return super.available() + end - next;
        }

        @Override
        public void close() throws IOException {
            super.close();
            Serial.println("closed");
        }
    }

    /** A subclass of another stream class of the program, failing after some bytes. */
    static final class Broken extends Text {
        private int left = 2;

        Broken(String text) {
            super(text);
        }

        @Override
        public int read() throws IOException {
            if (left == 0) {
                throw new IOException("broken");
            }
            left--;
            return super.read();
        }
    }

    static int sum(InputStream in) throws IOException {
        int total = 0;
        int value = in.read();
        while (value != -1) {
            total += value;
            value = in.read();
        }
        return total;
    }

    static void show(byte[] buffer, int count) {
        Serial.println(count);
        for (int i = 0; i < count; i++) {
            Serial.println(buffer[i]);
        }
    }

    public static void main(String[] args) throws Exception {
        byte[] buffer = new byte[8];
        InputStream text = new Text("abc");
        Serial.println(text.available());
        Serial.println(text.read());
        show(buffer, text.read(buffer, 0, 8));
        Serial.println(text.read(buffer, 0, 8));
        Serial.println(text.read(buffer, 0, 0));
        text.close();

        Text direct = new Text("xyz");
        show(buffer, direct.read(buffer));

        try (InputStream counted = new Counted(5)) {
            Serial.println(counted.available());
            show(buffer, counted.read(buffer, 0, 8));
            Serial.println(counted.available());
            Serial.println(sum(counted));
        }

        InputStream broken = new Broken("pqrs");
        show(buffer, broken.read(buffer, 0, 8));
        try {
            Serial.println(broken.read());
        } catch (IOException e) {
            Serial.println(e.getMessage());
        }
        try {
            text.read(buffer, 6, 4);
        } catch (IndexOutOfBoundsException e) {
            Serial.println("out of bounds");
        }
        Serial.println(sum(new Text("juno")));
    }
}
