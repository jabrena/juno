package io.github.jabrena.juno.backend.runtime;

import io.github.jabrena.juno.RuntimeLimits;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.linker.ThrowableTypes;

import java.util.List;

/**
 * Source text of the runtime shim's optional, self-contained C++ helper blocks for peripherals,
 * storage, strings, exceptions and 64-bit/floating-point arithmetic — each appended by
 * {@link RuntimeShim} only when the lowered program actually calls into it.
 *
 * @since 0.1.0
 */
public final class ShimLibraries {
    private final RuntimeSource runtimeSource = new RuntimeSource();


    /** USB HID mouse bindings; {@code Mouse.h} is an optional library, included only on use. */
    String mouseHelpers() {
        return runtimeSource.load("common/mouse.cpp");
    }

    /** One {@code Servo} per digital pin, attached on first use. */
    String servoHelpers() {
        return runtimeSource.load("common/servo.cpp");
    }

    /** {@code juno_pulse_in}: the core's {@code pulseIn} on the pin {@code pinExpression} names, from {@code pin}. */
    String pulseInHelpers(String pinExpression) {
        return runtimeSource.load("common/pulse-in.cpp").replace("${JUNO_PULSE_PIN}", pinExpression);
    }

    /** Register reads and writes on the primary {@code Wire} bus, with the core-bundled {@code Wire} library. */
    String i2cHelpers() {
        return i2cHelpers("");
    }

    /** {@link #i2cHelpers()} with {@code pinSetup}, a core's {@code Wire} pin selection, run before {@code Wire.begin()}. */
    String i2cHelpers(String pinSetup) {
        return i2cHelpers(pinSetup, "Wire");
    }

    /** {@link #i2cHelpers(String)} with the core's named {@code TwoWire} instance. */
    String i2cHelpers(String pinSetup, String bus) {
        return runtimeSource.load("common/i2c.cpp").replace("${JUNO_I2C_PIN_SETUP}", pinSetup)
                .replace("${JUNO_I2C_BUS}", bus);
    }

    /**
     * Register reads and writes on a numbered bus: bus n is {@code buses.get(n)}, the core's Wire n, and an empty name
     * leaves that number unused. {@code pinSetup} runs before {@code begin()} on the core's primary bus
     * ({@code primaryBus}), as {@link #i2cHelpers(String, String)} does.
     */
    String i2cBusHelpers(List<String> buses, String primaryBus, String pinSetup) {
        StringBuilder cases = new StringBuilder();
        StringBuilder beginCases = new StringBuilder();
        for (int bus = 0; bus < buses.size(); bus++) {
            String name = buses.get(bus);
            if (name.isEmpty()) {
                continue;
            }
            String setup = name.equals(primaryBus) ? pinSetup : "";
            cases.append("    case ").append(bus).append(":\n      return action(").append(name).append(");\n");
            beginCases.append("    case ").append(bus).append(":\n      ").append(setup).append(name)
                    .append(".begin();\n      break;\n");
        }
        return runtimeSource.load("common/i2c-bus.cpp").replace("${JUNO_I2C_BUS_CASES}", cases.toString())
                .replace("${JUNO_I2C_BUS_BEGIN_CASES}", beginCases.toString());
    }

    /** Byte transfers on a numbered hardware serial port: port n is {@code ports.get(n)}, the core's Serial n. */
    String uartHelpers(List<String> ports) {
        return uartHelpers(ports, "port.begin(static_cast<unsigned long>(baud));");
    }

    /**
     * {@link #uartHelpers(List)} with {@code beginOnPins}, the core's statement that opens a port on chosen RX and TX
     * pins ({@link io.github.jabrena.juno.backend.runtime.spi.CoreRuntime#uartBeginOnPins()}).
     */
    String uartHelpers(List<String> ports, String beginOnPins) {
        StringBuilder cases = new StringBuilder();
        for (int port = 0; port < ports.size(); port++) {
            String name = ports.get(port);
            if (!name.isEmpty()) {
                cases.append("    case ").append(port).append(":\n      return action(").append(name).append(");\n");
            }
        }
        return runtimeSource.load("common/uart.cpp").replace("${JUNO_UART_CASES}", cases.toString())
                .replace("${JUNO_UART_BEGIN_ON_PINS}", beginOnPins);
    }

    /** Named-secret slots in an AVR UNO's on-chip EEPROM, through the core's EEPROM library. */
    String eepromHelpers() {
        return runtimeSource.load("common/eeprom.cpp");
    }

    /** NXP SE050C2 binary-object storage through Arduino's SE05X library. */
    String se050Helpers() {
        return runtimeSource.load("common/se050.cpp");
    }

    /**
     * Full-duplex byte transfers on the primary {@code SPI} bus, with the core-bundled {@code SPI} library, and the
     * write-only block transfer the core sends its own way ({@link CoreRuntime#spiWriteSource()}).
     */
    String spiHelpers(CoreRuntime core) {
        return runtimeSource.load("common/spi.cpp") + runtimeSource.load(core.spiWriteSource());
    }

    /**
     * Framed bytes over 38 kHz infrared, bit-banged on two plain pins: 8 data bits LSB first, odd parity
     * and one stop bit at the configured baud rate, with a software carrier for a 0 bit when transmitting.
     * The receive pin is an IR demodulator module's output, which idles high and goes low in a burst.
     */
    String infraredHelpers() {
        return runtimeSource.load("common/infrared.cpp");
    }

    /**
     * The board's BLE central behind {@code BluetoothLe}: one scan-and-connect to the first device advertising a service,
     * one characteristic to write to and to read notifications from, and a disconnect. The protocol on top is Java.
     */
    String bleCentralHelpers(boolean threads) {
        return bleCentralHelpers(threads, CoreRuntime.BleNames.ARDUINO_BLE);
    }

    /** {@link #bleCentralHelpers(boolean)} over the BLE central {@code names} of the core. */
    String bleCentralHelpers(boolean threads, CoreRuntime.BleNames names) {
        String wait = threads
                ? """
                  extern "C" void juno_thread_yield();
                  static void juno_ble_wait() {
                    juno_thread_yield();
                  }"""
                : """
                  static void juno_ble_wait() {
                  }""";
        // Continuation lines line up with the ${JUNO_BLE_WAIT} placeholder's column in the template.
        return withBleNames(runtimeSource.load("common/ble-central.cpp")
                .replace("${JUNO_BLE_WAIT}", wait.replace("\n", "\n                ")), names);
    }

    /**
     * {@code BluetoothLe.scan} and its {@code scanned*} reads over the BLE central {@code names} of the core; needs
     * {@link #bleCentralHelpers(boolean, CoreRuntime.BleNames)} first. Without {@code duplicates} each device is heard
     * once, plus its scan response.
     */
    String bleScanHelpers(CoreRuntime.BleNames names, boolean duplicates) {
        String source = runtimeSource.load("common/ble-scan.cpp");
        return withBleNames(duplicates ? source : source.replace("""
                  // With duplicates, so each device's signal strength stays current and a late scan response still brings its name.
                  if (!BLE.scan(true)) {
                """, """
                  // Without duplicates: this board fetches the packets more slowly than a busy room sends them.
                  if (!BLE.scan(false)) {
                """), names);
    }

    private String withBleNames(String source, CoreRuntime.BleNames names) {
        return source.replace("BLEDevice", names.device())
                .replace("BLECharacteristic", names.characteristic())
                .replace("BLE.", names.central() + ".");
    }


    /**
     * Read-only {@code java.io.RandomAccessFile}: a handle into the same open-file table as {@code SdCard.open}.
     * Every failure leaves the JDK's own exception pending (the caller's call guard routes it to a handler) and
     * returns a value the program never reads. Needs {@link #sdHelpers()} and {@link #exceptionHelpers} first.
     */
    String randomAccessFileHelpers(int ioClassId, int fileNotFoundClassId, int eofClassId,
                                          int indexOutOfBoundsClassId) {
        return runtimeSource.load("common/random-access-file.cpp")
                .replace("${JUNO_RAF_IO}", Integer.toString(ioClassId))
                .replace("${JUNO_RAF_FILE_NOT_FOUND}", Integer.toString(fileNotFoundClassId))
                .replace("${JUNO_RAF_EOF}", Integer.toString(eofClassId))
                .replace("${JUNO_RAF_INDEX_OUT_OF_BOUNDS}", Integer.toString(indexOutOfBoundsClassId))
                .replace("${JUNO_THROWABLE_BYTES}", Integer.toString(ThrowableTypes.HEADER_BYTES))
                .replace("${JUNO_CLASS_ID_WORD}", Integer.toString(ThrowableTypes.CLASS_ID_OFFSET / Integer.BYTES))
                .replace("${JUNO_MESSAGE_WORD}", Integer.toString(ThrowableTypes.MESSAGE_OFFSET / Integer.BYTES));
    }

    /** Exposes the arena allocator's current usage and its fixed capacity. */
    String memoryHelpers() {
        return runtimeSource.load("common/memory.cpp");
    }

    /** {@code BoardMemory}'s external-memory figures over the core's PSRAM/SDRAM runtime, which precedes them. */
    String externalMemoryHelpers() {
        return runtimeSource.load("common/memory-external.cpp") + runtimeSource.load("common/memory-internal.cpp");
    }

    /** {@code BoardMemory}'s external-memory figures on a core without external memory: all zero. */
    String noExternalMemoryHelpers() {
        return runtimeSource.load("common/memory-external-none.cpp")
                + runtimeSource.load("common/memory-internal.cpp");
    }

    /** {@code SdCard.totalKiB()}/{@code freeKiB()} over the mounted volume; needs the SD helpers and I/O prelude first. */
    String sdCapacityHelpers() {
        return runtimeSource.load("common/sd-capacity.cpp");
    }

    /** Arduino core {@code random()}/{@code randomSeed()} bindings. */
    String randomHelpers() {
        return runtimeSource.load("common/random.cpp");
    }

    /**
     * What a core's {@code WiFi} library needs around its access point, as C++ statements: before it starts and before
     * the board joins a network (either may be empty), and to stop it.
     */
    public record AccessPointCalls(String beforeStart, String beforeJoin, String end) {

        /** For a library whose {@code beginAP} and {@code begin} need nothing before them. */
        public static AccessPointCalls endedBy(String end) {
            return new AccessPointCalls("", "", end);
        }
    }

    /**
     * {@code WiFiS3} station-mode bindings, shared by the cores whose {@code WiFi} has its {@code begin}/{@code beginAP}.
     */
    public String wifiHelpers(AccessPointCalls accessPoint) {
        return runtimeSource.load("common/wifi.cpp")
                .replace("${JUNO_WIFI_BEFORE_AP}", statement(accessPoint.beforeStart()))
                .replace("${JUNO_WIFI_BEFORE_JOIN}", statement(accessPoint.beforeJoin()))
                .replace("${JUNO_WIFI_END_AP}", accessPoint.end());
    }

    private static String statement(String code) {
        return code.isEmpty() ? "" : "  " + code + "\n";
    }

    /** Arduino SD read/append bindings plus a bounded, arena-backed {@code key=value} parser. */
    public String sdHelpers() {
        return sdHelpers(4, 16, 32, 64, 96);
    }

    /**
     * {@link #sdHelpers()} with explicit capacities: {@code openFiles} simultaneously open files, and a
     * {@code Properties} of {@code entries} entries of at most {@code keyBytes}/{@code valueBytes} (terminator
     * included), parsed from lines of at most {@code lineBytes}. An 8-bit board with a few KB of RAM uses smaller ones.
     */
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        return sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes, "", "juno_sd.begin(chipSelectPin)");
    }

    /** The SD helpers with a core-specific SPI driver declaration and {@code SdFat32.begin} expression. */
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes,
                            String spiDeclaration, String beginExpression) {
        return runtimeSource.load("common/sd.cpp").replace("${JUNO_SD_MAX_OPEN_FILES}", Integer.toString(openFiles))
                .replace("${JUNO_SD_SPI_DECLARATION}", spiDeclaration)
                .replace("${JUNO_SD_BEGIN_EXPRESSION}", beginExpression)
                .replace("${JUNO_PROPERTIES_MAX_ENTRIES}", Integer.toString(entries))
                .replace("${JUNO_PROPERTIES_KEY_CAPACITY}", Integer.toString(keyBytes))
                .replace("${JUNO_PROPERTIES_VALUE_CAPACITY}", Integer.toString(valueBytes))
                .replace("${JUNO_PROPERTIES_LINE_CAPACITY}", Integer.toString(lineBytes));
    }

    /**
     * {@code extern "C"} {@code juno_l*} helpers for 64-bit arithmetic, reused as plain C++ rather
     * than hand-rolled 64-bit assembly, consistent with this backend's existing shim-delegation
     * philosophy for anything nontrivial (see this class's doc).
     */
    String longHelpers() {
        return runtimeSource.load("common/long.cpp");
    }

    String runtimeStringHelpers() {
        return runtimeStrings() + runtimeStringDoubleFormatting() + runtimeStringOperations()
                + runtimeStringFloatingAppends();
    }

    /**
     * Arena copies of runtime text and {@code String.valueOf(int)}: the first part of {@link #runtimeStringHelpers()},
     * which an architecture without a binary64 {@code double} (AVR) combines with its own floating-point formatting.
     */
    String runtimeStrings() {
        return runtimeSource.load("common/runtime-strings.cpp")
                .replace("${JUNO_NUMBER_TEXT_BYTES}", Integer.toString(RuntimeLimits.NUMBER_TEXT_BYTES));
    }

    /** {@code juno_format_double} and {@code String.valueOf(double)} on the C {@code double}. */
    String runtimeStringDoubleFormatting() {
        return runtimeSource.load("thumb2/runtime-string-double-formatting.cpp");
    }

    /** {@code length}, {@code charAt}, {@code equals} and string concatenation of everything but floating point. */
    String runtimeStringOperations() {
        return runtimeSource.load("common/runtime-string-operations.cpp");
    }

    /** String concatenation of {@code float} and {@code double}, through {@code juno_format_double}. */
    String runtimeStringFloatingAppends() {
        return runtimeSource.load("thumb2/runtime-string-floating-appends.cpp");
    }

    /** The registered-stream table every {@code InputStream} call goes through on {@link InputStreamRoute#STREAMS}. */
    String inputStreamHelpers() {
        return runtimeSource.load("common/streams.cpp");
    }

    /** The check that tells a program's own {@code InputStream} objects from the board's stream handles. */
    String programInputStreamHelpers() {
        return runtimeSource.load("common/program-streams.cpp");
    }

    /**
     * {@code Json.rawText}: a byte range copied into a new arena {@code String} by {@link #runtimeStringHelpers()}'s
     * {@code juno_string_copy}, so it needs those helpers already declared.
     */
    String stringFromBytesHelpers() {
        return runtimeSource.load("common/runtime-string-from-bytes.cpp");
    }

    /**
     * {@code StringBuilder} is represented as an arena-allocated header (its {@code length} and
     * {@code capacity}, as two {@code int32_t}s) immediately followed by its {@code capacity}-byte
     * buffer — a single {@code juno_alloc} block, addressed by the header's own pointer (cast to
     * {@code int32_t} the same way every other handle in this file is). {@code toString()} copies
     * the written bytes into a new arena block of exactly their length, like every runtime {@code String}.
     */
    String stringBuilderHelpers() {
        return runtimeSource.load("common/string-builder.cpp");
    }

    /**
     * {@code athrow}'s runtime half: the thrown object's class id selects a handler when the throwing
     * method catches that class ({@code caughtMask} bit set); otherwise it reports the exception the
     * way the JVM does and panics. {@code throw null} reports a {@code NullPointerException}.
     */
    String exceptionHelpers(List<String> throwableClasses) {
        return exceptionHelpers(throwableClasses, 1);
    }

    /** Exception state is indexed by carrier only when generated threads can run on more than one core. */
    String exceptionHelpers(List<String> throwableClasses, int carrierCount) {
        StringBuilder names = new StringBuilder();
        if (throwableClasses.isEmpty()) {
            names.append("  \"\",\n"); // only `throw null` reaches the runtime; C++ forbids an empty array
        }
        for (String className : throwableClasses) {
            names.append("  \"").append(className.replace('/', '.')).append("\",\n");
        }
        String source = runtimeSource.load("common/exceptions.cpp").replace("${JUNO_THROWABLE_NAMES}", names.toString())
                .replace("${JUNO_CLASS_ID_WORD}", Integer.toString(ThrowableTypes.CLASS_ID_OFFSET / Integer.BYTES))
                .replace("${JUNO_MESSAGE_WORD}", Integer.toString(ThrowableTypes.MESSAGE_OFFSET / Integer.BYTES));
        if (carrierCount > 1) {
            source = source.replace("static int32_t juno_pending_exception = 0;", """
                    extern "C" uint32_t juno_port_carrier_id();
                    static int32_t juno_pending_exceptions[${JUNO_CARRIER_COUNT}] = {};
                    #define juno_pending_exception juno_pending_exceptions[juno_port_carrier_id()]
                    """.replace("${JUNO_CARRIER_COUNT}", Integer.toString(carrierCount)));
        }
        return source;
    }

    /** {@code extern "C"} float helpers, called from assembly with float values in core registers (see {@code JUNO_ASM_ABI}). */
    String floatHelpers() {
        return runtimeSource.load("thumb2/float.cpp");
    }

    /** {@code extern "C"} soft-float helpers for {@code double}; see {@link #floatHelpers}. */
    String doubleHelpers() {
        return runtimeSource.load("thumb2/double.cpp");
    }
}
