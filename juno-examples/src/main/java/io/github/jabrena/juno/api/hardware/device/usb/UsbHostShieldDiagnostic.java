package io.github.jabrena.juno.api.hardware.device.usb;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.device.usb.UsbHostShield;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Diagnoses an Arduino USB Host Shield on an UNO R4 WiFi without requiring a particular USB device driver.
 *
 * <p>The report separates MAX3421E/SPI initialization from USB device enumeration. If initialization fails, check the
 * shield seating, SPI connections and power jumpers. If initialization succeeds but enumeration fails, check the
 * shield's 5 V VBUS configuration and the attached USB device.
 *
 * <p>Stack the shield on the board, configure its USB VBUS for 5 V, and run:
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile juno:flash \
 *   -Djuno.main=io.github.jabrena.juno.api.hardware.device.usb.UsbHostShieldDiagnostic \
 *   -Djuno.board=arduino-uno-r4-wifi
 * ./mvnw -f juno-examples/pom.xml juno:monitor \
 *   -Djuno.board=arduino-uno-r4-wifi -Djuno.baudRate=115200
 * }</pre>
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class})
public final class UsbHostShieldDiagnostic {
    private UsbHostShieldDiagnostic() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1500);
        Serial.println("USB Host Shield diagnostic");

        UsbHostShield usb = new UsbHostShield();
        if (!usb.begin()) {
            Serial.print("MAX3421E initialization failed; revision=");
            Serial.println(usb.revision());
            Serial.println("Check SPI, shield seating, and 3.3 V power");
            return;
        }

        Serial.print("MAX3421E initialized; revision=");
        Serial.println(usb.revision());
        Serial.print("USB device connected: ");
        Serial.println(usb.isDeviceConnected());
        if (!usb.attach()) {
            Serial.println("USB enumeration failed");
            Serial.println("Check USB VBUS is 5 V and the device is supported");
            return;
        }

        Serial.print("USB device enumerated; vendor=0x");
        Serial.print(usb.vendorId());
        Serial.print(", product=0x");
        Serial.println(usb.productId());
    }
}
