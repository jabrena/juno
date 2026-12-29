package demo;

import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.Serial;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** The network and Bluetooth LE APIs the M5Stack CoreP4X gets from its Stamp-AddOn C6, compiled and linked together. */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xNetworkApi {
    private static final byte[] REPLY = {'o', 'k'};

    public static void main(String[] args) throws IOException, InterruptedException {
        Serial.begin(115200);
        StampAddOnC6 addOn = new StampAddOnC6();
        Serial.println(addOn.begin());
        Wifi wifi = addOn.getWifi();
        Serial.println(wifi.scanNetworks());
        Serial.println(addOn.getBluetoothLe().scan(1000));
        BluetoothHidHost host = addOn.getBluetoothHidHost();
        Serial.println(host.connect("remote", 1000));
        Serial.println(host.read(new byte[BluetoothHidHost.REPORT_CAPACITY], BluetoothHidHost.REPORT_CAPACITY));
        Serial.println(host.isConnected());
        host.disconnect();
        wifi.beginAP(Wifi.DEFAULT_ACCESS_POINT_SSID, Wifi.DEFAULT_ACCESS_POINT_PASSWORD);
        wifi.begin("network", "password");
        Serial.println(wifi.status());

        InetAddress peer = InetAddress.getByAddress(new byte[] {(byte) 192, (byte) 168, 1, 2});
        DatagramSocket datagrams = new DatagramSocket(4210);
        datagrams.send(new DatagramPacket(REPLY, REPLY.length, peer, 4210));
        datagrams.close();
        Socket socket = new Socket(peer, 7007);
        socket.getOutputStream().write(REPLY, 0, REPLY.length);
        socket.close();

        HttpServer server = HttpServer.create(new InetSocketAddress(80), 2);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, REPLY.length);
            exchange.getResponseBody().write(REPLY, 0, REPLY.length);
            exchange.getResponseBody().close();
        });
        server.start();

        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://example.com/")).build();
        Serial.println(client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }
}
