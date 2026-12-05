package io.github.jabrena.juno.maven;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Materializes the reviewed ML-KEM source beside a generated sketch when its shim reaches the provider. */
final class PqcSourceInstaller {
    private static final String FEATURE_MARKER = "juno_mlkem_key_pair";

    void install(Path sketchDirectory, String runtimeShim, Path nativeDirectory) {
        if (!runtimeShim.contains(FEATURE_MARKER)) {
            return;
        }
        Path provider = nativeDirectory.resolve("mlkem-native");
        Path adapter = nativeDirectory.resolve("arduino/mlkem_adapter.cpp");
        Path entropy = nativeDirectory.resolve("arduino/ra4m1_randombytes.cpp");
        Path entropyHeader = nativeDirectory.resolve("arduino/ra4m1_randombytes.h");
        if (!Files.isDirectory(provider) || !Files.isRegularFile(adapter) || !Files.isRegularFile(entropy)
                || !Files.isRegularFile(entropyHeader)) {
            throw new ArduinoCliException("ML-KEM is reachable, but the reviewed native provider sources are missing "
                    + "from " + nativeDirectory);
        }
        try {
            copyTree(provider, sketchDirectory.resolve("juno-pqc/mlkem-native"));
            Files.copy(adapter, sketchDirectory.resolve("juno_mlkem_adapter.cpp"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(entropy, sketchDirectory.resolve("juno_ra4m1_randombytes.cpp"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(entropyHeader, sketchDirectory.resolve("ra4m1_randombytes.h"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(provider.resolve("mlkem_native.c"), sketchDirectory.resolve("juno_mlkem_native.c"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new ArduinoCliException("Cannot materialize ML-KEM provider sources in " + sketchDirectory + ": "
                    + exception.getMessage());
        }
    }

    private void copyTree(Path source, Path target) throws IOException {
        try (Stream<Path> paths = Files.walk(source)) {
            for (Path path : paths.toList()) {
                Path relative = source.relativize(path);
                Path destination = target.resolve(relative);
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
