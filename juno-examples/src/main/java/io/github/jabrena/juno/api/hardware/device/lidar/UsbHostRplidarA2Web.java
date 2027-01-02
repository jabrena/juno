package io.github.jabrena.juno.api.hardware.device.lidar;

import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.lidar.RplidarA2;
import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.hardware.device.usb.UsbHostShield;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.net.InetSocketAddress;

/**
 * Shows what a RPLIDAR A2 (A2M8) sees as a live map in a web browser: the lidar reaches an UNO R4 WiFi through the
 * Arduino USB Host Shield, as in {@link UsbHostRplidarA2Scan}, and the board serves a page on port 80 that fetches
 * the latest revolution about five times a second and draws it. Open {@code http://<address>/}; the address is
 * printed over Serial every 50 revolutions. The lidar can be unplugged and plugged in again while the program runs.
 *
 * <p>The Wi-Fi network comes from the board's secret store ({@code wifi.ssid}, {@code wifi.password}); no SD card is
 * needed, which matters because an SD shield's chip select is D10, the USB controller's too. The server answers on
 * a virtual thread, whose request handling needs a bigger carrier stack than the R4's default, hence {@code juno.Xss}:
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash -Djuno.Xss=5120 -Djuno.Xmx=7168 \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.device.lidar.UsbHostRplidarA2Web -Djuno.board=arduino-uno-r4-wifi
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class})
public final class UsbHostRplidarA2Web {
    private static final int RETRY_MILLIS = 2000;
    private static final int SPIN_UP_MILLIS = 2000;
    private static final int SCAN_ATTEMPTS = 3;
    /** A revolution takes 100 to 200 ms: this long without one means the lidar stopped or rebooted. */
    private static final int STALL_MILLIS = 3000;
    private static final int LOG_EVERY = 50;
    private static final int MAX_WIFI_ATTEMPTS = 30;
    private static final int HTTP_PORT = 80;
    private static final int BACKLOG = 4;

    private UsbHostRplidarA2Web() {
    }

    public static void main(String[] args) throws IOException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);
        Serial.println("USB Host Shield + RPLIDAR A2 + web map");

        Wifi wifi = MCU.getWifi();
        int[] address = new int[4];
        if (!joinWifi(wifi)) {
            return;
        }
        LidarSnapshot snapshot = new LidarSnapshot();
        LidarWebPage page = new LidarWebPage(snapshot);
        HttpServer server = HttpServer.create(new InetSocketAddress(HTTP_PORT), BACKLOG);
        server.createContext("/scan", exchange -> page.scan(exchange));
        server.createContext("/", exchange -> page.index(exchange));
        server.start();
        printAddress(wifi, address);

        UsbHostShield usb = new UsbHostShield();
        Cp210xSerial bridge = new Cp210xSerial(usb);
        RplidarA2 lidar = new RplidarA2(bridge);
        Clock clock = MCU.getClock();
        int[] scan = new int[RplidarA2.DEGREES];

        while (!usb.begin()) {
            Serial.print("MAX3421E not found, revision ");
            Serial.println(usb.revision());
            Delay.millis(RETRY_MILLIS);
        }
        while (true) {
            if (connect(bridge, lidar)) {
                scanUntilLost(lidar, clock, scan, snapshot, wifi, address);
                Serial.print("lidar lost after ");
                Serial.print(lidar.revolutions());
                Serial.println(" revolutions, reconnecting");
            }
            Delay.millis(RETRY_MILLIS);
        }
    }

    /** Joins the network named in the secret store; {@code false} when that fails. */
    private static boolean joinWifi(Wifi wifi) {
        wifi.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        for (int attempt = 0; attempt < MAX_WIFI_ATTEMPTS && wifi.status() != Wifi.STATUS_CONNECTED; attempt++) {
            Delay.millis(1000);
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            Serial.println("WiFi connection failed");
            return false;
        }
        Serial.println("WiFi connected");
        return true;
    }

    /** Enumerates the adapter, starts the motor and the scan; {@code false} when any step fails. */
    private static boolean connect(Cp210xSerial bridge, RplidarA2 lidar) {
        if (!lidar.begin()) {
            Serial.print("adapter not ready, error ");
            Serial.println(bridge.lastError());
            return false;
        }
        lidar.startMotor();
        Delay.millis(SPIN_UP_MILLIS);
        for (int attempt = 0; attempt < SCAN_ATTEMPTS; attempt++) {
            if (lidar.startScan()) {
                Serial.println("scanning");
                return true;
            }
        }
        Serial.print("scan not acknowledged, resetting the lidar; error ");
        Serial.println(bridge.lastError());
        lidar.reset();
        return false;
    }

    /** Publishes every revolution until the adapter is lost or none completes for {@link #STALL_MILLIS}. */
    private static void scanUntilLost(
            RplidarA2 lidar, Clock clock, int[] scan, LidarSnapshot snapshot, Wifi wifi, int[] address) {
        int lastRevolution = clock.millis();
        while (lidar.isConnected() && clock.millis() - lastRevolution < STALL_MILLIS) {
            if (lidar.poll(scan)) {
                lastRevolution = clock.millis();
                int revolution = lidar.revolutions();
                snapshot.publish(revolution, scan);
                if (revolution % LOG_EVERY == 0) {
                    Serial.print("rev ");
                    Serial.print(revolution);
                    Serial.print(", ");
                    printAddress(wifi, address);
                }
            }
        }
    }

    private static void printAddress(Wifi wifi, int[] address) {
        wifi.localIP(address);
        Serial.print("map at http://");
        Serial.print(address[0]);
        Serial.print(".");
        Serial.print(address[1]);
        Serial.print(".");
        Serial.print(address[2]);
        Serial.print(".");
        Serial.print(address[3]);
        Serial.println("/");
    }
}
