package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Converts {@code ICONS.TXT} into {@code ICONS.BIN}, so an edited text catalog reaches the board.
 *
 * <pre>{@code
 * java -cp <juno-examples classpath> io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter \
 *   juno-examples/src/main/resources/ai/dm/logofinder/ICONS.TXT \
 *   juno-examples/src/main/resources/ai/dm/logofinder/ICONS.BIN
 * }</pre>
 *
 * @since 0.3.0
 */
public final class IconCatalogConverter {
    private IconCatalogConverter() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: IconCatalogConverter <ICONS.TXT> <ICONS.BIN>");
        }
        byte[] binary = convert(Files.readString(Path.of(args[0])));
        Files.write(Path.of(args[1]), binary);
        System.out.println(args[1] + ": " + binary.length + " bytes");
    }

    public static byte[] convert(String text) throws IOException {
        return new IconCatalogFile().write(new IconCatalogText().parse(text));
    }
}
