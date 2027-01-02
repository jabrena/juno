package io.github.jabrena.juno.api.hardware.net.socket;

import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

/**
 * Small UDP probe for the UNO Q: echoes every packet it receives on port 4210 back to its sender, and broadcasts a
 * {@code juno} hello to port 4211 every five seconds, reporting both at 115200 baud. The hello goes to another port
 * because Linux delivers a broadcast to the board's own socket too, which would then echo to itself without end.
 *
 * <p>From a computer on the same network, {@code nc -u <board-ip> 4210} sends packets and shows the echoes. The board's
 * Linux side is already on the Wi-Fi network, so the program has no credentials.
 *
 * @since 0.3.0
 */
@Board(ArduinoUnoQBoard.class)
public final class QSocketDatagramEcho {
    private static final Clock CLOCK = MCU.getClock();

    private static final int PORT = 4210;
    private static final int HELLO_PORT = 4211;
    private static final int HELLO_INTERVAL_MILLIS = 5000;
    private static final int POLL_MILLIS = 10;

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        MCU.getWifi().begin("", "");
        try {
            echo();
        } catch (IOException e) {
            Serial.println("udp listen failed");
        }
    }

    /** Broadcasts a hello on a timer and echoes each datagram; each receive waits at most one poll interval. */
    private static void echo() throws IOException {
        DatagramSocket socket = new DatagramSocket(PORT);
        socket.setSoTimeout(POLL_MILLIS);
        Serial.println("listening on port 4210");
        InetAddress broadcast = InetAddress.getByAddress(new byte[] {(byte) 255, (byte) 255, (byte) 255, (byte) 255});
        byte[] hello = {'j', 'u', 'n', 'o', '\n'};
        DatagramPacket helloPacket = new DatagramPacket(hello, hello.length, broadcast, HELLO_PORT);
        byte[] packet = new byte[256];
        DatagramPacket incoming = new DatagramPacket(packet, packet.length);
        int lastHello = CLOCK.millis() - HELLO_INTERVAL_MILLIS;
        while (true) {
            if (CLOCK.millis() - lastHello >= HELLO_INTERVAL_MILLIS) {
                Serial.println(send(socket, helloPacket) ? "broadcast=ok" : "broadcast=failed");
                lastHello = CLOCK.millis();
            }
            socket.receive(incoming);
            if (incoming.getLength() > 0) {
                Serial.print("received=");
                Serial.print(incoming.getLength());
                Serial.print(" from port ");
                Serial.print(incoming.getPort());
                Serial.print(" echo=");
                Serial.println(send(socket, incoming) ? "ok" : "failed");
            }
        }
    }

    /** Sends one datagram, reporting a failed send instead of ending the echo loop. */
    private static boolean send(DatagramSocket socket, DatagramPacket packet) {
        try {
            socket.send(packet);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
