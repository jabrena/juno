package io.github.jabrena.juno.api.hardware.ota;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.http.Json;
import io.github.jabrena.juno.hardware.net.http.JsonValue;
import io.github.jabrena.juno.hardware.ota.Ota;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Updates its own firmware over Wi-Fi. Every ten seconds it reads {@code firmware.json} from the update server, for
 * example {@code {"version":2,"size":1048576,"sha256":"<64 hex digits>"}}, and when the version is newer than its own
 * {@link #VERSION} it streams {@code firmware.bin} from the same server into the inactive flash slot, checks its
 * SHA-256 and restarts into it. The new image confirms itself once Wi-Fi connects; if it cannot connect it rolls back,
 * and if it restarts before confirming, the bootloader returns to this one.
 *
 * <p>The board's secret store holds {@code wifi.ssid}, {@code wifi.password} and {@code ota.url}, the server's base
 * URL ending in {@code /}, such as {@code http://192.168.1.10:8000/}. {@code juno:verify} leaves the image to serve in
 * {@code target/juno/OtaFirmwareUpdateAsm/build/OtaFirmwareUpdateAsm.ino.bin}.
 *
 * @since 0.3.0
 */
@Board({LilygoTDisplayS3Board.class, M5StackCardputerBoard.class, M5StackChainCaptainBoard.class})
public final class OtaFirmwareUpdate {
    /** This image's version: build the next one with a larger number. */
    private static final int VERSION = 1;
    private static final int HTTP_OK = 200;
    private static final int PROGRESS_STEP = 128 * 1024;
    private static final Ota OTA = MCU.getOta();
    private static final Wifi WIFI = MCU.getWifi();
    private static final byte[] BUFFER = new byte[4096];

    private OtaFirmwareUpdate() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        boolean pending = OTA.isPendingVerify();
        report(pending ? "booted, pending" : "booted");
        SecretStore store = MCU.getSecretStore();
        if (!connectWifi(store)) {
            if (pending) {
                Serial.println("ota no wifi: rolling back");
                OTA.rollback();
            }
            return;
        }
        if (pending) {
            OTA.confirm();
            report("confirmed");
        }
        String base = store.getString("ota.url");
        if (base == null) {
            Serial.println("ota no ota.url in the secret store");
            return;
        }
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest manifest = HttpRequest.newBuilder(URI.create(base + "firmware.json")).build();
        HttpRequest firmware = HttpRequest.newBuilder(URI.create(base + "firmware.bin")).build();
        while (true) {
            report("running");
            check(client, manifest, firmware);
            Delay.millis(10_000);
        }
    }

    private static void check(HttpClient client, HttpRequest manifest, HttpRequest firmware)
            throws InterruptedException {
        HttpResponse<String> reply;
        try {
            reply = client.send(manifest, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            Serial.println("ota manifest unreachable");
            return;
        }
        if (reply.statusCode() != HTTP_OK) {
            Serial.print("ota manifest status=");
            Serial.println(reply.statusCode());
            return;
        }
        JsonValue update = Json.parse(reply.body());
        int version = update.get("version").asInt();
        if (version <= VERSION) {
            return;
        }
        Serial.print("ota installing version=");
        Serial.println(version);
        int status = install(client, firmware, update.get("size").asInt(), update.get("sha256").asString());
        if (status != Ota.OK) {
            Serial.print("ota install failed status=");
            Serial.println(status);
            return;
        }
        Serial.println("ota installed: restarting");
        Delay.millis(500);
        OTA.restart();
    }

    private static int install(HttpClient client, HttpRequest firmware, int size, String sha256)
            throws InterruptedException {
        int status = OTA.begin(size);
        if (status != Ota.OK) {
            return status;
        }
        try {
            HttpResponse<InputStream> reply = client.send(firmware, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = reply.body()) {
                if (reply.statusCode() != HTTP_OK) {
                    OTA.abort();
                    return Ota.ERROR_IMAGE;
                }
                int total = 0;
                int nextReport = PROGRESS_STEP;
                for (int read = body.read(BUFFER, 0, BUFFER.length); read > 0;
                        read = body.read(BUFFER, 0, BUFFER.length)) {
                    int written = OTA.write(BUFFER, read);
                    if (written != read) {
                        return written < 0 ? written : Ota.ERROR_WRITE;
                    }
                    total = total + read;
                    if (total >= nextReport) {
                        Serial.print("ota bytes=");
                        Serial.println(total);
                        nextReport = nextReport + PROGRESS_STEP;
                    }
                }
            }
        } catch (IOException e) {
            OTA.abort();
            return Ota.ERROR_WRITE;
        }
        return OTA.end(sha256);
    }

    private static void report(String state) {
        Serial.print("ota version=");
        Serial.print(VERSION);
        Serial.print(" slot=");
        Serial.print(OTA.runningSlot());
        Serial.print(" ");
        Serial.println(state);
    }

    private static boolean connectWifi(SecretStore store) {
        WIFI.begin(store.getString("wifi.ssid"), store.getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < 30) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        if (WIFI.status() == Wifi.STATUS_CONNECTED) {
            Serial.println("ota wifi connected");
            return true;
        }
        Serial.print("ota wifi connection failed status=");
        Serial.println(WIFI.status());
        return false;
    }
}
