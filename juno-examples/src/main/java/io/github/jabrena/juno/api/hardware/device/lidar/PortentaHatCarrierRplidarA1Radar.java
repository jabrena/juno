package io.github.jabrena.juno.api.hardware.device.lidar;

import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.lidar.RplidarA1;
import io.github.jabrena.juno.hardware.device.tft.Mhs35TftDisplay;
import io.github.jabrena.juno.hardware.device.usb.Cp210xSerial;
import io.github.jabrena.juno.hardware.device.usb.UsbHost;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * A live radar of a RPLIDAR A1 (the development kit's A1M1-R1, later sold as A1M8-R1) on a Portenta H7: the lidar's USB adapter plugs into the Portenta Hat Carrier's
 * USB-A socket, and the MHS-3.5 display on the carrier's header draws every revolution as red dots on a polar grid
 * ({@link RadarView}): 0 degrees at the top, clockwise, range rings in millimetres. Tap the screen to zoom between 1, 2,
 * 4 and 8 metres. The lidar can be unplugged and plugged in again while the program runs; the screen says so and the
 * program connects again. Every fiftieth revolution is also logged to Serial. The A1 switches its motor with the
 * adapter's DTR line rather than a PWM command ({@link RplidarA1}), and turns at about 5.5 revolutions a second; the
 * same view draws an A2's revolutions in {@link PortentaHatCarrierRplidarA2Radar}.
 *
 * <p>Seat the Portenta on the Hat Carrier with the MHS-3.5 on its header, plug the adapter into the carrier's USB-A
 * socket and the board's USB-C into the computer. Install the host library once with
 * {@code arduino-cli lib install Arduino_USBHostMbed5}.
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.device.lidar.PortentaHatCarrierRplidarA1Radar \
 *   -Djuno.board=arduino-portenta-h7
 * ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-portenta-h7 -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.3.0
 */
@Board({ArduinoPortentaH7Board.class})
public final class PortentaHatCarrierRplidarA1Radar {
    private static final int RETRY_MILLIS = 2000;
    private static final int SPIN_UP_MILLIS = 2000;
    private static final int SCAN_ATTEMPTS = 3;
    /** An A1 revolution takes about 180 ms: this long without one means the lidar stopped or rebooted. */
    private static final int STALL_MILLIS = 3000;
    private static final int LOG_EVERY = 50;

    private PortentaHatCarrierRplidarA1Radar() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);
        Serial.println("Portenta Hat Carrier radar: RPLIDAR A1 + MHS-3.5");

        PortentaHatCarrier carrier = new PortentaHatCarrier();
        Mhs35TftDisplay tft = new Mhs35TftDisplay(carrier);
        RadarView view = new RadarView(tft);
        UsbHost usb = carrier.getUsbHost();
        Cp210xSerial bridge = new Cp210xSerial(usb);
        RplidarA1 lidar = new RplidarA1(bridge);
        Clock clock = MCU.getClock();
        int[] scan = new int[RplidarA1.DEGREES];
        int[] info = new int[RplidarA1.INFO_LENGTH];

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

    /** Enumerates the adapter, starts the motor and the scan; {@code false} sends the caller round again. */
    private static boolean connect(RplidarA1 lidar, Cp210xSerial bridge, int[] info) {
        if (!lidar.begin()) {
            Serial.print("adapter not ready: error ");
            Serial.println(bridge.lastError());
            return false;
        }
        lidar.startMotor();
        Delay.millis(SPIN_UP_MILLIS);
        if (lidar.info(info)) {
            Serial.print("model ");
            Serial.print(info[0]);
            Serial.print(" (series A");
            Serial.print(RplidarA1.series(info[0]));
            Serial.print("), firmware ");
            Serial.print(info[1]);
            Serial.print(".");
            Serial.print(info[2]);
            Serial.print(", hardware ");
            Serial.println(info[3]);
        } else {
            Serial.println("no answer to GET_INFO");
        }
        Serial.print("lidar health ");
        Serial.println(lidar.health());
        for (int attempt = 0; attempt < SCAN_ATTEMPTS; attempt++) {
            if (lidar.startScan()) {
                Serial.println("scanning");
                return true;
            }
        }
        if (lidar.startForceScan()) {
            Serial.println("scanning (forced)");
            return true;
        }
        Serial.print("scan not acknowledged, resetting the lidar; error ");
        Serial.println(bridge.lastError());
        lidar.reset();
        return false;
    }

    /** Draws revolutions until the adapter is lost or none completes for {@link #STALL_MILLIS}; a tap zooms. */
    private static void scanUntilLost(RplidarA1 lidar, Clock clock, int[] scan, RadarView view, Mhs35TftDisplay tft) {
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
                    Serial.println(" ms");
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
