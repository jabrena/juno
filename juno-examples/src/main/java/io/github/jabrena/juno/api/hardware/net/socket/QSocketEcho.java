package io.github.jabrena.juno.api.hardware.net.socket;

import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;

/**
 * Small TCP socket probe against a computer on the same network: keeps one connection open to an echo server on the
 * computer's port 7007 and every five seconds writes a line and reads the same number of bytes back, reporting each
 * exchange at 115200 baud. The connection is opened once, not per exchange, so the loop allocates nothing.
 *
 * <p>Set {@link #PEER} to the computer's address first: {@link SocketEcho} finds its peer over UDP, which the UNO Q does
 * not have yet. The board's Linux side is already on the Wi-Fi network, so the program has no credentials. Start the echo
 * server before the program; the UNO Q page of the site has one in a single command.
 */
@Board(ArduinoUnoQBoard.class)
public final class QSocketEcho {
    /** The computer that runs the echo server. */
    private static final byte[] PEER = {(byte) 192, (byte) 168, 1, 10};
    private static final int ECHO_PORT = 7007;
    private static final int LINE_LENGTH = 11;
    private static final int READ_TIMEOUT_MILLIS = 3000;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        MCU.getWifi().begin("", "");
        try {
            echo(InetAddress.getByAddress(PEER));
        } catch (IOException e) {
            Serial.println("tcp echo failed: is the echo server running?");
        }
    }

    /** Keeps one connection to the peer and exchanges a line with it every five seconds. */
    private static void echo(InetAddress peer) throws IOException {
        byte[] line = {'h', 'e', 'l', 'l', 'o', ' ', 'j', 'u', 'n', 'o', '\n'};
        byte[] reply = new byte[LINE_LENGTH];
        Serial.println("connecting to the echo server");
        Socket socket = new Socket(peer, ECHO_PORT);
        socket.setSoTimeout(READ_TIMEOUT_MILLIS);
        Serial.println("connected");
        while (true) {
            Serial.print("tcp exchange match=");
            Serial.println(exchange(socket, line, reply) ? 1 : 0);
            Delay.millis(5000);
        }
    }

    /** Writes {@code line} and reads the echo back into {@code reply}; a failed exchange reports {@code false}. */
    private static boolean exchange(Socket socket, byte[] line, byte[] reply) {
        try {
            socket.getOutputStream().write(line, 0, line.length);
            return readFully(socket.getInputStream(), reply) && sameBytes(line, reply);
        } catch (IOException e) {
            return false;
        }
    }

    /** One read returns what has arrived so far, which can be part of the line. */
    private static boolean readFully(InputStream input, byte[] target) throws IOException {
        int length = 0;
        while (length < target.length) {
            int count = input.read(target, length, target.length - length);
            if (count < 0) {
                return false;
            }
            length += count;
        }
        return true;
    }

    private static boolean sameBytes(byte[] expected, byte[] actual) {
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != actual[i]) {
                return false;
            }
        }
        return true;
    }
}
