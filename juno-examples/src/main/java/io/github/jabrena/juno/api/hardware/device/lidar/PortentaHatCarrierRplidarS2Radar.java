package io.github.jabrena.juno.api.hardware.device.lidar;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.lidar.RplidarS2;
import io.github.jabrena.juno.hardware.device.tft.Mhs35TftDisplay;
import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.hardware.device.usb.UsbHost;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * A live radar of a RPLIDAR S2 (S2M1) on a Portenta H7: the lidar's USB adapter plugs into the Portenta Hat Carrier's
 * USB-A socket, and the MHS-3.5 display on the carrier's header draws every revolution as red dots on a polar grid
 * ({@link RadarView}): 0 degrees at the top, clockwise, range rings in millimetres, the nearest return of each degree.
 * The S2 reaches 30 metres, so a tap on the screen zooms between 1, 2, 4, 8, 16 and 30 metres. The lidar can be
 * unplugged and plugged in again while the program runs; the screen says so and the program connects again. At start
 * the lidar's model, health and scan mode go to Serial, and every fiftieth revolution is logged there too.
 *
 * <p>The S2 talks at 1,000,000 baud, spins its motor up by itself when a scan starts, and streams its typical scan
 * mode, DenseBoost, as dense capsules ({@link RplidarS2}); the same view draws an A2's revolutions in
 * {@link PortentaHatCarrierRplidarA2Radar}.
 *
 * <p>Seat the Portenta on the Hat Carrier with the MHS-3.5 on its header, plug the adapter into the carrier's USB-A
 * socket and the board's USB-C into the computer. Install the host library once with
 * {@code arduino-cli lib install Arduino_USBHostMbed5}.
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.device.lidar.PortentaHatCarrierRplidarS2Radar \
 *   -Djuno.board=arduino-portenta-h7
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-portenta-h7 -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.3.0
 */
@Board({ArduinoPortentaH7Board.class})
public final class PortentaHatCarrierRplidarS2Radar {
    private static final int RETRY_MILLIS = 2000;
    private static final int SCAN_ATTEMPTS = 3;
    /** The motor spins up after the scan starts: this long without a revolution means the lidar stopped or rebooted. */
    private static final int STALL_MILLIS = 4000;
    private static final int LOG_EVERY = 50;
    private static final int[] RANGES_MM = {1000, 2000, 4000, 8000, 16000, 30000};

    private PortentaHatCarrierRplidarS2Radar() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);
        Serial.println("Portenta Hat Carrier radar: RPLIDAR S2 + MHS-3.5");

        PortentaHatCarrier carrier = new PortentaHatCarrier();
        Mhs35TftDisplay tft = new Mhs35TftDisplay(carrier);
        RadarView view = new RadarView(tft, RANGES_MM);
        UsbHost usb = carrier.getUsbHost();
        Cp210xSerial bridge = new Cp210xSerial(usb);
        RplidarS2 lidar = new RplidarS2(bridge);
        Clock clock = MCU.getClock();
        int[] scan = new int[RplidarS2.DEGREES];
        int[] info = new int[RplidarS2.INFO_LENGTH];

        view.redraw();
        status(tft, "starting the USB host          ");
        while (!usb.begin()) {
            Delay.millis(RETRY_MILLIS);
        }
        while (true) {
            status(tft, "waiting for the lidar          ");
            if (connect(lidar, bridge, info)) {
                view.redraw();
                scanUntilLost(lidar, clock, scan, view, tft);
                Serial.print("lidar lost after ");
                Serial.print(lidar.revolutions());
                Serial.print(" revolutions, USB error ");
                Serial.println(bridge.lastError());
                status(tft, "lidar lost, reconnecting       ");
            }
            Delay.millis(RETRY_MILLIS);
        }
    }

    /** Enumerates the adapter, reports the lidar and starts its typical scan; {@code false} sends the caller round. */
    private static boolean connect(RplidarS2 lidar, Cp210xSerial bridge, int[] info) {
        if (!lidar.begin()) {
            Serial.print("adapter not ready: error ");
            Serial.println(bridge.lastError());
            return false;
        }
        if (lidar.info(info)) {
            Serial.print("model ");
            Serial.print(info[0]);
            Serial.print(", firmware ");
            Serial.print(info[1]);
            Serial.print(".");
            Serial.print(info[2]);
            Serial.print(", hardware ");
            Serial.println(info[3]);
        } else {
            Serial.println("no answer to GET_INFO");
        }
        int health = lidar.health();
        Serial.print("lidar health ");
        Serial.println(health);
        if (health == RplidarS2.HEALTH_ERROR) {
            Serial.println("protection stop, resetting the lidar");
            lidar.reset();
        }
        int mode = lidar.typicalScanMode();
        Serial.print("typical scan mode ");
        Serial.print(mode);
        Serial.print(", answer type ");
        Serial.print(lidar.scanModeAnswerType(mode));
        Serial.print(", ");
        Serial.print(lidar.scanModeSampleRate(mode));
        Serial.println(" samples/s");
        for (int attempt = 0; attempt < SCAN_ATTEMPTS; attempt++) {
            if (lidar.startScan()) {
                Serial.print("scanning, answer type ");
                Serial.println(lidar.answerType());
                return true;
            }
        }
        Serial.print("scan not acknowledged, resetting the lidar; error ");
        Serial.println(bridge.lastError());
        lidar.reset();
        return false;
    }

    /** Draws revolutions until the adapter is lost or none completes for {@link #STALL_MILLIS}; a tap zooms. */
    private static void scanUntilLost(RplidarS2 lidar, Clock clock, int[] scan, RadarView view, Mhs35TftDisplay tft) {
        int lastRevolution = clock.millis();
        boolean touched = false;
        while (lidar.isConnected() && clock.millis() - lastRevolution < STALL_MILLIS) {
            if (lidar.poll(scan)) {
                int now = clock.millis();
                int period = now - lastRevolution;
                lastRevolution = now;
                int revolution = lidar.revolutions();
                view.show(scan, revolution, period > 0 ? 10_000 / period : 0);
                if (revolution % LOG_EVERY == 0) {
                    Serial.print("rev ");
                    Serial.print(revolution);
                    Serial.print(", range ");
                    Serial.print(view.rangeMillimetres());
                    Serial.print(" mm, period ");
                    Serial.print(period);
                    Serial.print(" ms, samples ");
                    Serial.print(lidar.nodes());
                    Serial.print(", bad capsules ");
                    Serial.println(lidar.checksumErrors());
                }
                boolean pressed = tft.readTouch();
                if (pressed && !touched) {
                    view.nextRange();
                    Serial.print("zoom to ");
                    Serial.print(view.rangeMillimetres());
                    Serial.println(" mm");
                }
                touched = pressed;
            }
        }
    }

    private static void status(Mhs35TftDisplay tft, String message) {
        tft.setTextSize(1);
        tft.setTextColor(Display.YELLOW, Display.BLACK);
        tft.setCursor(4, 4);
        tft.print(message);
    }
}
