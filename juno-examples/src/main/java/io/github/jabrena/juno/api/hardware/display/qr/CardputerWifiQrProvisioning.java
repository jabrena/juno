package io.github.jabrena.juno.api.hardware.display.qr;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.WifiProvisioner;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.qr.QrCode;
import io.github.jabrena.juno.util.qr.QrErrorCorrection;

import java.util.UUID;

/**
 * Wi-Fi provisioning with a QR code on the Cardputer's display. The board opens a setup access point with a random
 * passphrase and shows it as a QR code: scanning it joins the phone to the access point. The setup page, at the
 * address shown next to the code, lists the networks around; pick one and type its password. The board joins it, and
 * on success {@link WifiProvisioner#serve} saves it as {@code wifi.ssid} and {@code wifi.password} in the secret
 * store, and the display shows which network the board is connected to. A failed join reopens the access point, so
 * the form can be submitted again.
 *
 * @since 0.3.0
 */
@Board(M5StackCardputerBoard.class)
public final class CardputerWifiQrProvisioning {
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";

    private CardputerWifiQrProvisioning() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        SecretStore store = MCU.getSecretStore();
        QrCode qr = new QrCode();
        int[] address = new int[4];

        UUID random = UUID.randomUUID();
        String apSsid = randomText("Juno-", random.getMostSignificantBits() >>> 32, 4);
        String apPassword = randomText("", random.getLeastSignificantBits(), 12);
        status(display, Display.WHITE, "Scanning Wi-Fi networks...");
        WifiProvisioner.openAccessPoint(apSsid, apPassword, address);
        String url = "http://" + address[0] + "." + address[1] + "." + address[2] + "." + address[3] + "/";

        showSetup(display, qr, apSsid, apPassword, url);
        Serial.println("Scan the QR code to join " + apSsid + ", then open " + url);

        boolean saved = WifiProvisioner.serve(apSsid, apPassword, store);
        String ssid = store.getString(WifiProvisioner.SSID_KEY);
        if (saved && ssid != null) {
            status(display, Display.GREEN, "Connected to " + ssid);
            Serial.println("Connected to " + ssid);
        } else {
            status(display, Display.YELLOW, "Connected, but not saved");
            Serial.println("Connected, but the credentials were not saved");
        }
        while (true) {
            Delay.millis(1000);
        }
    }

    /** Draws the access point's QR code on the left and how to reach the setup page on the right. */
    private static void showSetup(Display display, QrCode qr, String apSsid, String apPassword, String url) {
        display.fillScreen(Display.BLACK);
        qr.encodeWifi(apSsid, apPassword, QrErrorCorrection.MEDIUM);
        int scale = qr.scaleToFit(display.height());
        qr.draw(display, 0, 0, scale);
        int x = qr.pixelSize(scale) + 6;
        display.setTextSize(1);
        display.setTextColor(Display.CYAN, Display.BLACK);
        line(display, x, 8, "Juno Wi-Fi setup");
        display.setTextColor(Display.WHITE, Display.BLACK);
        line(display, x, 32, "1. Scan to join");
        line(display, x, 44, apSsid);
        line(display, x, 68, "2. Open in browser");
        line(display, x, 80, url);
        line(display, x, 104, "3. Pick your Wi-Fi");
        display.flush();
    }

    private static void status(Display display, int color, String text) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setTextColor(color, Display.BLACK);
        display.setCursor(4, display.height() / 2 - 8);
        display.println(text);
        display.flush();
    }

    private static void line(Display display, int x, int y, String text) {
        display.setCursor(x, y);
        display.print(text);
    }

    /** {@code prefix} followed by {@code count} characters of {@link #ALPHABET} taken five bits at a time. */
    private static String randomText(String prefix, long bits, int count) {
        StringBuilder text = new StringBuilder(32);
        text.append(prefix);
        long remaining = bits;
        for (int i = 0; i < count; i++) {
            text.append(ALPHABET.charAt((int) (remaining & 31)));
            remaining = remaining >>> 5;
        }
        return text.toString();
    }
}
