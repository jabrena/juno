package io.github.jabrena.juno.maven;

import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;

/**
 * Generates and verifies the sketch, then flashes it: over USB, through the discovered board port and Arduino CLI, or,
 * with {@code -Djuno.ota.host=<address>}, over Wi-Fi to a running program that is waiting for an update (see
 * {@link NetworkFirmwareUpload}).
 *
 * @since 0.1.0
 */
@Mojo(name = "flash", requiresDependencyResolution = ResolutionScope.COMPILE)
public final class FlashMojo extends AbstractJunoMojo {
    /** The address of a board in OTA mode: sends the image over Wi-Fi instead of USB. */
    @Parameter(property = "juno.ota.host")
    private @Nullable String otaHost;

    @Override
    void run() {
        CompiledSketch sketch = compileSketch();
        ArduinoCli cli = arduinoCli();
        verifySketch(cli, sketch);
        String host = otaHost;
        if (host != null && !host.isBlank()) {
            flashOverWifi(sketch, host.strip());
            return;
        }
        String port = resolvePort(cli, sketch.fqbn());
        getLog().info("Flashing Arduino sketch");
        upload(cli, sketch, port);
    }

    /**
     * Sends the application image; for a program on two cores, the M7 and M4 images joined into one
     * ({@link DualCoreImage}), so the update installs both.
     */
    private void flashOverWifi(CompiledSketch sketch, String host) {
        if (sketch.picoSecureFirmware()) {
            throw new ArduinoCliException("-Djuno.ota.host sends one application image, and this program also needs "
                    + "the Pico's secure firmware: flash it over USB");
        }
        Path image = binary(sketch.directory());
        NetworkFirmwareUpload upload = NetworkFirmwareUpload.create(getLog());
        if (sketch.coprocessor().isEmpty()) {
            upload.upload(host, image);
            return;
        }
        Coprocessor coprocessor = sketch.coprocessor().get();
        DualCoreImage layout = DualCoreImage.forFqbn(coprocessor.fqbn()).orElseThrow(() -> new ArduinoCliException(
                "-Djuno.ota.host cannot place the second core's image for " + coprocessor.fqbn()
                        + ": flash it over USB"));
        byte[] joined = layout.combine(NetworkFirmwareUpload.read(image),
                NetworkFirmwareUpload.read(binary(coprocessor.directory())));
        getLog().info("Joined the M7 and M4 images: the M4 image starts at offset " + layout.m4Offset());
        upload.upload(host, image.getFileName() + " + M4", joined);
    }

    private static Path binary(Path sketchDirectory) {
        return ArduinoCli.binariesDirectory(sketchDirectory).resolve(sketchDirectory.getFileName() + ".ino.bin");
    }
}
