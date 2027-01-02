package io.github.jabrena.juno.api.hardware.net.http;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.BoardModel;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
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
 * Downloads bodies larger than the client's own buffer with the JDK's {@code BodyHandlers.ofInputStream()}: the body
 * stays on the connection and is read a piece at a time into the program's 1 KiB buffer, so its size has no limit and
 * the download allocates nothing per request. One body has a {@code Content-Length}, the other arrives in chunks;
 * each line prints the status, the bytes read and a checksum of them, every ten seconds.
 *
 * @since 0.3.0
 */
@Board({ArduinoUnoR4WiFiBoard.class, ArduinoUnoQBoard.class, ArduinoPortentaH7Board.class, ArduinoNanoEsp32Board.class,
        LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class})
public final class JdkHttpStreamDownload {
    private static final Wifi WIFI = MCU.getWifi();
    private static final String SIZED = "https://example.com/";
    private static final String CHUNKED = "https://httpbin.org/stream-bytes/16384?seed=7&chunk_size=1000";

    private JdkHttpStreamDownload() {
    }

    public static void main(String[] args) throws InterruptedException {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        if (!connectWifi()) {
            return;
        }
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest sized = HttpRequest.newBuilder(URI.create(SIZED)).build();
        HttpRequest chunked = HttpRequest.newBuilder(URI.create(CHUNKED)).build();
        byte[] buffer = new byte[1024];
        while (true) {
            download(client, sized, "sized", buffer);
            download(client, chunked, "chunked", buffer);
            Delay.millis(10_000);
        }
    }

    private static void download(HttpClient client, HttpRequest request, String name, byte[] buffer)
            throws InterruptedException {
        try {
            HttpResponse<InputStream> reply = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            int total = 0;
            int checksum = 0;
            try (InputStream body = reply.body()) {
                for (int read = body.read(buffer, 0, buffer.length); read > 0;
                        read = body.read(buffer, 0, buffer.length)) {
                    for (int i = 0; i < read; i++) {
                        checksum = checksum * 31 + (buffer[i] & 0xFF);
                    }
                    total = total + read;
                }
            }
            Serial.print(name);
            Serial.print(" status=");
            Serial.print(reply.statusCode());
            Serial.print(" bytes=");
            Serial.print(total);
            Serial.print(" checksum=");
            Serial.println(checksum);
        } catch (IOException e) {
            Serial.print(name);
            Serial.println(" failed");
        }
    }

    private static boolean connectWifi() {
        if (MCU.getBoardModel() == BoardModel.UNO_Q) {
            // Its Linux side has joined the network already, and keeps the credentials.
            WIFI.begin("", "");
        } else {
            WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        }
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < 30) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        if (WIFI.status() == Wifi.STATUS_CONNECTED) {
            Serial.println("wifi connected");
            return true;
        }
        Serial.println("wifi connection failed");
        return false;
    }
}
