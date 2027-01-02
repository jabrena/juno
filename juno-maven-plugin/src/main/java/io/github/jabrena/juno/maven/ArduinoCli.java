package io.github.jabrena.juno.maven;

import io.github.jabrena.juno.board.Fqbn;
import io.github.jabrena.juno.thirdparty.bearssl.BearSslLibrary;
import io.github.jabrena.juno.thirdparty.pico.secure.PicoSecureFirmware;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The {@code arduino-cli} commands the Maven goals run, behind a {@link CommandExecutor}.
 *
 * @since 0.1.0
 */
final class ArduinoCli {
    private static final String UNO_Q_FQBN = "arduino:zephyr:unoq";
    private static final String PORTENTA_H7_FQBN = "arduino:mbed_portenta:envie_m7";
    /** The Portenta H7 menu option that builds the M4 coprocessor image, which never uses SdFat. */
    private static final String PORTENTA_M4_OPTION = "target_core=cm4";
    /** The Hat Carrier's microSD slot is SDMMC, which SdFat reaches only through its generic block device interface. */
    private static final String SDFAT_BLOCK_DEVICE_INTERFACE =
            "compiler.cpp.extra_flags=-DUSE_BLOCK_DEVICE_INTERFACE=1";

    private final String executable;
    private final CommandExecutor executor;
    private final Consumer<String> output;
    private final BearSslLibrary bearSsl = new BearSslLibrary();
    private final BoardListJsonParser boardListParser = new BoardListJsonParser();
    /** How long {@code board list} waits for ports, such as {@code 10s}; {@code null} keeps Arduino CLI's default. */
    private final @Nullable String discoveryTimeout;

    ArduinoCli(String executable, Consumer<String> output) {
        this(executable, new SystemCommandExecutor(), output);
    }

    ArduinoCli(String executable, CommandExecutor executor, Consumer<String> output) {
        this(executable, executor, output, null);
    }

    ArduinoCli(String executable, CommandExecutor executor, Consumer<String> output,
            @Nullable String discoveryTimeout) {
        this.executable = requireText(executable, "Arduino CLI executable");
        this.executor = executor;
        this.output = output;
        this.discoveryTimeout = discoveryTimeout;
    }

    void installCore(String platform) {
        run(captured("core", "install", requireText(platform, "platform")));
    }

    void installCore(String platform, String additionalUrl) {
        run(captured("core", "install", requireText(platform, "platform"), "--additional-urls",
                requireText(additionalUrl, "additional URL")));
    }

    void installLibrary(String library) {
        run(captured("lib", "install", requireText(library, "library")));
    }

    /**
     * Compiles the sketch and copies its binaries into {@link #binariesDirectory(Path)}, where an over-the-air update
     * finds the application image ({@code <sketch>.ino.bin} on the ESP32 boards).
     */
    void compile(String fqbn, Path sketchDirectory) {
        String requiredFqbn = requireText(fqbn, "FQBN");
        List<String> arguments = new ArrayList<>(List.of("compile", "--fqbn", requiredFqbn));
        Fqbn target = Fqbn.of(requiredFqbn);
        if (PORTENTA_H7_FQBN.equals(target.board()) && !target.hasOption(PORTENTA_M4_OPTION)) {
            arguments.addAll(List.of("--build-property", SDFAT_BLOCK_DEVICE_INTERFACE));
        } else if (UNO_Q_FQBN.equals(target.board())) {
            // The Zephyr core has no TLS server; arduino-cli compiles the library only into sketches that include it.
            arguments.addAll(List.of("--library", absolute(bundledBearSsl(sketchDirectory))));
        }
        arguments.addAll(List.of("--output-dir", absolute(binariesDirectory(sketchDirectory))));
        arguments.add(absolute(sketchDirectory));
        run(captured(arguments.toArray(String[]::new)));
    }

    /** Installs BearSSL beside the generated sketches ({@code target/juno/libraries}), once per version. */
    private Path bundledBearSsl(Path sketchDirectory) {
        Path libraries = sketchDirectory.toAbsolutePath().normalize().resolveSibling("libraries");
        try {
            return bearSsl.installInto(libraries);
        } catch (IOException exception) {
            throw new ArduinoCliException("Could not install " + BearSslLibrary.NAME + " into " + libraries, exception);
        }
    }

    /** Where {@link #compile} leaves a sketch's binaries: its {@code build} folder, which Arduino CLI never compiles. */
    static Path binariesDirectory(Path sketchDirectory) {
        return sketchDirectory.resolve("build");
    }

    /**
     * Compiles a Pico 2 W sketch that runs under Juno's TrustZone secure firmware: its RAM stops below the 8 KB the
     * firmware keeps, its flash writes go through the firmware's gateway, and the build goes to
     * {@code buildDirectory}, where the firmware is then installed into its UF2.
     */
    void compileForPicoSecureFirmware(String fqbn, Path sketchDirectory, Path buildDirectory) {
        run(captured("compile", "--fqbn", requireText(fqbn, "FQBN"), "--build-property",
                PicoSecureFirmware.RAM_LENGTH_PROPERTY, "--build-property", PicoSecureFirmware.LINKER_WRAPS_PROPERTY,
                "--build-path", absolute(buildDirectory), absolute(sketchDirectory)));
    }

    /** Uploads the build in {@code inputDirectory}, as {@link #compileForPicoSecureFirmware} left it. */
    void upload(String fqbn, String port, Path sketchDirectory, Path inputDirectory) {
        upload(fqbn, port, sketchDirectory, inputDirectory, null);
    }

    /**
     * {@link #upload(String, String, Path, Path)}, narrowed to the DFU device with USB serial {@code dfuSerial} when
     * it is given (see {@link DfuUploadPattern}).
     */
    void upload(String fqbn, String port, Path sketchDirectory, Path inputDirectory, @Nullable String dfuSerial) {
        List<String> arguments = uploadArguments(fqbn, port, sketchDirectory, dfuSerial);
        arguments.addAll(List.of("--input-dir", absolute(inputDirectory), absolute(sketchDirectory)));
        run(captured(arguments.toArray(String[]::new)));
    }

    void upload(String fqbn, String port, Path sketchDirectory) {
        upload(fqbn, port, sketchDirectory, (String) null);
    }

    /** {@link #upload(String, String, Path)}, narrowed to the DFU device with USB serial {@code dfuSerial} if given. */
    void upload(String fqbn, String port, Path sketchDirectory, @Nullable String dfuSerial) {
        List<String> arguments = uploadArguments(fqbn, port, sketchDirectory, dfuSerial);
        arguments.add(absolute(sketchDirectory));
        run(captured(arguments.toArray(String[]::new)));
    }

    /**
     * {@link #upload(String, String, Path, String)}, leaving the board in its DFU bootloader afterwards, so that the
     * next upload, of the board's other image, starts before either image runs.
     */
    void uploadStaying(String fqbn, String port, Path sketchDirectory, @Nullable String dfuSerial) {
        String requiredFqbn = requireText(fqbn, "FQBN");
        DfuUploadPattern staying = dfuUploadPattern(requiredFqbn, sketchDirectory).staying();
        String property = dfuSerial != null && !dfuSerial.isBlank()
                ? staying.selecting(dfuSerial.trim()) : staying.asProperty();
        run(captured("upload", "--port", requireText(port, "port"), "--fqbn", requiredFqbn, "--upload-property",
                property, absolute(sketchDirectory)));
    }

    private List<String> uploadArguments(String fqbn, String port, Path sketchDirectory, @Nullable String dfuSerial) {
        String requiredFqbn = requireText(fqbn, "FQBN");
        List<String> arguments = new ArrayList<>(List.of("upload", "--port", requireText(port, "port"), "--fqbn",
                requiredFqbn));
        if (dfuSerial != null && !dfuSerial.isBlank()) {
            arguments.addAll(List.of("--upload-property",
                    dfuUploadPattern(requiredFqbn, sketchDirectory).selecting(dfuSerial.trim())));
        }
        return arguments;
    }

    /** The board's dfu-util recipe as arduino-cli resolves it, read without printing the properties. */
    private DfuUploadPattern dfuUploadPattern(String fqbn, Path sketchDirectory) {
        Command command = captured("compile", "--fqbn", fqbn, "--show-properties=unexpanded",
                absolute(sketchDirectory));
        CommandResult result = executor.execute(command);
        checkExit(command, result);
        return DfuUploadPattern.from(fqbn, result.output());
    }

    /**
     * Deliberately omits {@code --fqbn}: {@code arduino-cli monitor} (confirmed on 1.5.1) exits
     * immediately with status 0 and no diagnostic output whenever {@code --fqbn} is passed alongside
     * {@code --port}, regardless of environment — silently doing nothing instead of opening the
     * monitor. {@code --port} plus an explicit {@code --config baudrate=...} (always supplied by
     * {@code MonitorMojo}) is sufficient; {@code --fqbn} isn't needed for baud-rate defaulting here.
     */
    void monitor(String port, int baudRate) {
        monitor(port, baudRate, true, true);
    }

    /**
     * As {@link #monitor(String, int)}, with the port's DTR and RTS lines asserted or released: a released line is
     * passed as {@code --config dtr=off} or {@code --config rts=off}, and an asserted one is left to Arduino CLI's
     * default, which asserts it.
     */
    void monitor(String port, int baudRate, boolean dtr, boolean rts) {
        if (baudRate <= 0) {
            throw new ArduinoCliException("Monitor baud rate must be greater than zero");
        }
        List<String> arguments = new ArrayList<>(List.of("monitor", "--port", requireText(port, "port"),
                "--config", "baudrate=" + baudRate));
        if (!dtr) {
            arguments.addAll(List.of("--config", "dtr=off"));
        }
        if (!rts) {
            arguments.addAll(List.of("--config", "rts=off"));
        }
        run(command(Command.Mode.INTERACTIVE, arguments.toArray(String[]::new)));
    }

    /**
     * The port of the one connected board with {@code fqbn}, or {@code configuredPort} after checking such a board
     * is really connected there. An explicitly selected serial port with no board identity is also accepted: boards
     * such as the AI Thinker ESP32-CAM normally connect through a generic USB-UART adapter that Arduino CLI cannot
     * identify by FQBN. A board listed on several protocols, such as the Nano ESP32's DFU and serial ports, resolves
     * to its only serial port: the monitor needs it, and the upload tool finds the board by itself.
     */
    String resolvePort(String fqbn, Optional<String> configuredPort) {
        String requiredFqbn = requireText(fqbn, "FQBN");
        List<DetectedPort> detectedPorts = boardList();
        List<DetectedPort> matchingPorts = detectedPorts.stream()
                .filter(port -> port.hosts(requiredFqbn))
                .toList();
        List<String> matching = addresses(matchingPorts);
        return configuredPort.map(String::trim).filter(port -> !port.isBlank())
                .map(requested -> requireConnected(requested, requiredFqbn, matching, detectedPorts))
                .orElseGet(() -> onlyMatching(requiredFqbn, matching, serialAddresses(matchingPorts)));
    }

    private List<String> addresses(List<DetectedPort> ports) {
        return ports.stream().map(DetectedPort::address).toList();
    }

    private List<String> serialAddresses(List<DetectedPort> ports) {
        return addresses(ports.stream().filter(port -> port.protocol().equals("serial")).toList());
    }

    List<DetectedPort> boardList() {
        Command command = discoveryTimeout == null
                ? captured("board", "list", "--json")
                : captured("board", "list", "--json", "--discovery-timeout", discoveryTimeout);
        CommandResult result = executor.execute(command);
        checkExit(command, result);
        return boardListParser.parse(result.output());
    }

    private String requireConnected(String requested, String fqbn, List<String> matching,
                                   List<DetectedPort> detectedPorts) {
        boolean knownMatchingBoard = detectedPorts.stream()
                .anyMatch(port -> port.address().equals(requested) && port.hosts(fqbn));
        boolean unknownSerialPort = detectedPorts.stream()
                .anyMatch(port -> port.address().equals(requested) && port.protocol().equals("serial")
                        && port.fqbns().isEmpty());
        boolean knownDifferentBoard = detectedPorts.stream()
                .anyMatch(port -> port.address().equals(requested) && !port.fqbns().isEmpty()
                        && !port.hosts(fqbn));
        if ((!knownMatchingBoard && !unknownSerialPort) || knownDifferentBoard) {
            throw new ArduinoCliException("Configured port '" + requested + "' is not a connected " + fqbn
                    + " board. Matching ports: " + (matching.isEmpty() ? "(none)" : String.join(", ", matching)));
        }
        return requested;
    }

    private String onlyMatching(String fqbn, List<String> matching, List<String> serialMatching) {
        return switch (matching.size()) {
            case 0 -> throw new ArduinoCliException("No connected board matching " + fqbn
                    + " was found. Connect the board or set -Djuno.port=<port> after checking juno:boards.");
            case 1 -> matching.getFirst();
            default -> {
                if (serialMatching.size() == 1) {
                    yield serialMatching.getFirst();
                }
                throw new ArduinoCliException("Multiple boards matching " + fqbn + " were found: "
                        + String.join(", ", matching) + ". Select one with -Djuno.port=<port>.");
            }
        };
    }

    private Command captured(String... arguments) {
        return command(Command.Mode.CAPTURED, arguments);
    }

    private Command command(Command.Mode mode, String... arguments) {
        List<String> commandLine = new ArrayList<>();
        commandLine.add(executable);
        commandLine.addAll(List.of(arguments));
        return new Command(commandLine, mode);
    }

    private void run(Command command) {
        CommandResult result = executor.execute(command);
        if (!command.isInteractive() && result.hasOutput()) {
            output.accept(result.output().stripTrailing());
        }
        checkExit(command, result);
    }

    private void checkExit(Command command, CommandResult result) {
        if (!result.succeeded()) {
            String detail = result.hasOutput() ? ": " + result.output().strip() : "";
            throw new ArduinoCliException("Command failed with exit code " + result.exitCode() + ": "
                    + command.display() + detail);
        }
    }

    private String absolute(Path directory) {
        return directory.toAbsolutePath().normalize().toString();
    }

    private String requireText(@Nullable String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ArduinoCliException(label + " must not be blank");
        }
        return value.trim();
    }
}
