package io.github.jabrena.juno.maven;

import org.apache.maven.plugin.logging.Log;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/**
 * Sends a built firmware image to a running board over Wi-Fi, instead of over USB: one
 * {@code POST http://<host>/ota?size=<bytes>&sha256=<64 hex digits>} with the image as the body. A program that takes
 * updates this way (an example's OTA mode, juno-doom's update screen) accepts the upload only while someone has put the
 * board in its update mode, checks the image's SHA-256, installs it and restarts into it.
 *
 * <p>The request carries only the headers it needs: the boards keep a few hundred bytes of request headers, and an
 * HTTP/2 upgrade offer would only waste them, so the client speaks HTTP/1.1.
 *
 * @since 0.3.0
 */
final class NetworkFirmwareUpload {
    private static final int HTTP_OK = 200;
    private static final int HTTP_CONFLICT = 409;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /** Writing the board's flash paces the upload: a 2 MiB image over a slow link still finishes well inside this. */
    private static final Duration UPLOAD_TIMEOUT = Duration.ofMinutes(5);

    private final HttpClient client;
    private final Log log;

    NetworkFirmwareUpload(HttpClient client, Log log) {
        this.client = client;
        this.log = log;
    }

    static NetworkFirmwareUpload create(Log log) {
        return new NetworkFirmwareUpload(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build(), log);
    }

    /** Sends {@code image} to the board at {@code host}, an address with an optional {@code :port}. */
    void upload(String host, Path image) {
        upload(host, image.getFileName().toString(), read(image));
    }

    /** Sends {@code bytes}, named {@code name} in the log, to the board at {@code host}. */
    void upload(String host, String name, byte[] bytes) {
        String sha256 = sha256(bytes);
        URI target = URI.create("http://" + host + "/ota?size=" + bytes.length + "&sha256=" + sha256);
        log.info("Sending " + name + " (" + bytes.length + " bytes, SHA-256 " + sha256 + ") to "
                + host + " over Wi-Fi");
        HttpRequest request = HttpRequest.newBuilder(target)
                .timeout(UPLOAD_TIMEOUT)
                .header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        HttpResponse<String> reply = send(request, host);
        String answer = reply.body().strip();
        if (reply.statusCode() == HTTP_CONFLICT) {
            throw new ArduinoCliException("The board at " + host + " is not waiting for an update: put it in OTA mode "
                    + "first (" + answer + ")");
        }
        if (reply.statusCode() != HTTP_OK) {
            throw new ArduinoCliException("The board at " + host + " refused the image (HTTP " + reply.statusCode()
                    + "): " + answer);
        }
        log.info("Board answered: " + answer);
    }

    private HttpResponse<String> send(HttpRequest request, String host) {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ArduinoCliException("Cannot send the image to " + host + ": " + e.getMessage()
                    + " (is the board on this network, and is that its address?)", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ArduinoCliException("Interrupted while sending the image to " + host, e);
        }
    }

    static byte[] read(Path image) {
        if (!Files.isRegularFile(image)) {
            throw new ArduinoCliException("No firmware image at " + image + ": arduino-cli did not leave one");
        }
        try {
            return Files.readAllBytes(image);
        } catch (IOException e) {
            throw new ArduinoCliException("Cannot read " + image + ": " + e.getMessage(), e);
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every JDK provides SHA-256", e);
        }
    }
}
