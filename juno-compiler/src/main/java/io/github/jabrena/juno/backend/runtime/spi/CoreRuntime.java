package io.github.jabrena.juno.backend.runtime.spi;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.board.ArduinoCore;

import java.util.List;
import java.util.Optional;

/**
 * Everything the generated code needs to know about the {@link ArduinoCore} it links against: the
 * symbols {@code Delay} lowers to and the runtime shim's {@code yield()}/delay glue. The Thumb-2
 * code generator itself is identical for every core of an {@link io.github.jabrena.juno.board.Architecture}; each
 * board-to-core difference lives in exactly one implementation instead of being branched on across the backend.
 *
 * <p>The implementations live in {@code backend.runtime.core}, one per {@link ArduinoCore}, and are obtained through
 * {@code CoreRuntimes.of}. This interface depends on nothing else in the backend, so the shim and the code generators
 * can both use it without depending on each other or on a specific core.
 *
 * @since 0.1.0
 */
public interface CoreRuntime {

    /** Whether the M5 peripheral shim uses the M5Unified global instead of the Cardputer-specific global. */
    default boolean usesM5Unified() {
        return false;
    }

    /** Whether the onboard SD socket only works once the M5 device has started, because M5Unified switches its power. */
    default boolean sdCardNeedsM5Device() {
        return false;
    }

    /**
     * Number of Juno carriers supplied by this core. A carrier is the scheduler context that runs generated Java on
     * one hardware core. The default keeps every existing single-core port byte-for-byte unchanged.
     */
    default int carrierCount() {
        return 1;
    }

    /** C++ helpers for the recursive lock around runtime entry points on a dual-carrier core. */
    default String runtimeLock() {
        return "";
    }

    /** Target memory barrier instruction for volatile accesses on a dual-carrier core. */
    default String memoryBarrierInstruction() {
        return "";
    }

    /** Atomic wide-field helpers, emitted only for dual-carrier threaded programs. */
    default String wideAccessHelpers() {
        return "";
    }

    /**
     * The statement that moves every register a parked carrier's frames may hold onto its stack, so a collector on
     * another carrier finds the references in them. The default makes GCC save the callee-saved registers.
     */
    default String registerSpill() {
        return "__builtin_unwind_init();";
    }

    /** What {@link #registerSpill()} needs declared before the collector uses it, if anything; nothing by default. */
    default String registerSpillDeclaration() {
        return "";
    }

    /**
     * Board menu options the sketch needs on top of the board's FQBN when its threads run on {@code carrierCount}
     * carriers, each starting with a comma; none by default.
     */
    default String fqbnOptions(int carrierCount) {
        return "";
    }

    /**
     * The shim function the sketch's {@code setup()} hands the entry point to when threads run on
     * {@code carrierCount} carriers, or {@code ""} when {@code setup()} calls the entry point itself.
     */
    default String mainLauncher(int carrierCount) {
        return "";
    }

    /**
     * The image a second core runs when threads run on {@code carrierCount} carriers and that core cannot run the
     * program image itself (the Portenta H7's Cortex-M4); absent by default.
     */
    default Optional<CoprocessorImage> coprocessorImage(int carrierCount) {
        return Optional.empty();
    }

    /**
     * The function a call to the board's libraries goes through when threads run on {@code carrierCount} carriers and
     * one of them is a core without those libraries (the Portenta H7's Cortex-M4): it runs the call on the core that
     * has them. Absent by default: every carrier calls the libraries directly.
     */
    default Optional<String> nativeCallDispatcher(int carrierCount) {
        return Optional.empty();
    }

    /**
     * Where the stop-the-world handshake keeps each carrier's in-Java and parked flags and the stopping flag, in place
     * of plain statics, for a core whose carriers do not share a coherent view of ordinary RAM (the Portenta H7, whose
     * M7 caches it and whose M4 does not). The text may declare what the runtime emitted after it needs first.
     */
    default Optional<String> carrierGcState() {
        return Optional.empty();
    }

    /** A statement, starting with a newline, run by a collector once every other carrier is stopped; none by default. */
    default String worldStoppedStatement() {
        return "";
    }

    /**
     * The instruction emitted before every load of a {@code volatile} field when threads run on {@code carrierCount}
     * carriers, so the load sees what another carrier stored before its volatile store; none by default.
     */
    default String volatileLoadFence(int carrierCount) {
        return "";
    }

    /**
     * For a code generator that cannot emit {@link #volatileLoadFence} itself (the LLVM backend): the {@code extern "C"}
     * function, taking and returning nothing, to call before every load of a {@code volatile} field when threads run
     * on {@code carrierCount} carriers; absent by default.
     */
    default Optional<String> volatileLoadAcquireFunction(int carrierCount) {
        return Optional.empty();
    }

    /**
     * The {@code double} helpers generated code calls when threads run on {@code carrierCount} carriers, in place of
     * the architecture's own, for a core whose carriers do not all have a double-precision FPU (the Portenta H7's
     * Cortex-M4); absent by default.
     */
    default Optional<String> doubleHelpers(int carrierCount) {
        return Optional.empty();
    }

    /**
     * Whether safepoints ask the port for the end of a time slice when threads run on {@code carrierCount} carriers;
     * the default is {@link #asksPortForSlices()} on any number.
     */
    default boolean asksPortForSlices(int carrierCount) {
        return asksPortForSlices();
    }

    /** The runtime lock and wide-field helpers when threads run on {@code carrierCount} carriers, else nothing. */
    default String carrierRuntime(int carrierCount) {
        return carrierCount > 1 ? runtimeLock() + wideAccessHelpers() : "";
    }

    /** The symbol {@code Delay.millis} branches to, taking the delay in r0. */
    String delayMillisFunction();

    /** The C++ statement that restarts the microcontroller, for {@code MCU.reboot(int)}. */
    String rebootStatement();

    /** The symbol {@code Delay.micros} branches to, taking the delay in r0. */
    String delayMicrosFunction();

    /**
     * The symbol generated code calls for the Arduino GPIO function {@code arduinoFunction} ({@code pinMode},
     * {@code digitalWrite}, {@code digitalRead}, {@code analogRead} or {@code analogWrite}): the function itself,
     * unless the core defines it as a macro the assembly cannot call, in which case its shim wrapper.
     */
    default String gpioFunction(String arduinoFunction) {
        return arduinoFunction;
    }

    /** Logical values returned by the portable {@code D0..D13} names. A core wrapper translates them when needed. */
    default String gpioDigitalPins() {
        return "0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13";
    }

    /** Logical values returned by the portable {@code A0..A5} names. A core wrapper translates them when needed. */
    default String gpioAnalogPins() {
        return "14, 15, 16, 17, 18, 19";
    }

    /** Juno's mode token for a board's INPUT constant. */
    default int gpioInputMode() {
        return 0;
    }

    /** Juno's mode token for a board's OUTPUT constant. */
    default int gpioOutputMode() {
        return 1;
    }

    /** Juno's mode token for a board's INPUT_PULLUP constant. */
    default int gpioInputPullupMode() {
        return 2;
    }

    /** Additional board-specific digital GPIO numbers accepted by the name resolver, or {@code -1} for none. */
    default String gpioAdditionalDigitalPins() {
        return "-1";
    }

    /** Additional board-specific analog GPIO numbers accepted by the name resolver, or {@code -1} for none. */
    default String gpioAdditionalAnalogPins() {
        return "-1";
    }

    /** C++ type accepted by an AVR core's {@code pinMode}; classic AVR cores use byte constants. */
    default String avrPinModeType() {
        return "uint8_t";
    }

    /** C++ type accepted by an AVR core's {@code digitalWrite}; classic AVR cores use byte constants. */
    default String avrPinStatusType() {
        return "uint8_t";
    }

    /** The Arduino digital pin number {@code Gpio.getBuiltinLed()} resolves to on this core's board. */
    int builtinLedPin();

    /** The core's LED matrix class ({@code Arduino_LED_Matrix.h} names it differently on each core). */
    String ledMatrixType();

    /** How many columns the board's LED matrix has; it always has {@link #LED_MATRIX_ROWS} rows. */
    int ledMatrixColumns();

    /** Rows of every supported board's LED matrix. */
    int LED_MATRIX_ROWS = 8;

    /** The 32-bit words one frame of the board's LED matrix occupies (96 pixels on the UNO R4). */
    default int ledMatrixWords() {
        return (ledMatrixColumns() * LED_MATRIX_ROWS + 31) / 32;
    }

    /**
     * Core-provided headers for network access and, when requested, UDP. UNO R4 uses WiFiS3
     * directly.
     */
    String wifiIncludes(boolean udp);

    /** Core-specific implementation of the portable {@code Wifi} intrinsics. */
    String wifiHelpers();

    /**
     * The core's half of the board's HTTP server ({@code NativeHttpServer}): defines
     * {@code juno_http_server_begin}, {@code JunoHttpClient}, the {@code juno_http_server_client} the
     * shared request parser reads from, {@code juno_http_server_next_client()} (true once a client is
     * waiting and stored in {@code juno_http_server_client}) and {@code juno_http_server_release()}
     * (called after the response, so the core can forget the finished connection).
     */
    String httpServerTransport();

    /**
     * {@link #httpServerTransport()} for a program that calls {@code NativeHttpServer.beginTls}: the same contract, plus
     * {@code juno_http_server_begin_tls}, with each accepted connection wrapped in a TLS server session. Only cores
     * whose boards declare the {@code HTTPS_SERVER} capability provide it; the linker rejects the call elsewhere first.
     */
    default String httpsServerTransport() {
        throw new IllegalStateException("This core has no TLS server; the linker should have rejected beginTls");
    }

    /** Declaration of the core's single UDP transport instance. */
    String udpDeclaration();

    /** Optional adapter for the generic {@code Tcp} transport's {@code JunoTcpClient}. */
    default String tcpClientHelpers() {
        return "";
    }

    /** Definitions the types of {@link #httpClientType()} and {@link #httpsClientType()} need, when the core has none. */
    default String httpClientHelpers() {
        return "";
    }

    /** Core-specific header required by the HTTPS client implementation. */
    String httpsInclude();

    /** Optional core-specific HTTPS adapter emitted before the HTTP codec. */
    String httpsHelpers();

    /** The HTTPS adapter for a program that checks servers against {@code trust}. */
    default String httpsHelpers(HttpsTrust trust) {
        return httpsHelpers();
    }

    /**
     * The STARTTLS client's trust setup, placed before it connects. A core without a verified trust setup fails closed
     * instead of allowing an unauthenticated TLS session.
     */
    default String smtpStarttlsTrust() {
        return "return -13;";
    }

    /** The includes the STARTTLS client needs, emitted with the shim's other includes. */
    default String smtpStarttlsInclude() {
        return "#include <ESP_SSLClient.h>\n";
    }

    /** File-scope helpers the STARTTLS client needs, emitted before the STARTTLS function. */
    default String smtpStarttlsHelpers() {
        return "";
    }

    /** Declares the STARTTLS client as {@code client} and sets it up, before its trust is installed. */
    default String smtpStarttlsClient() {
        return "WiFiClient plainClient;\n  ESP_SSLClient client;\n  client.setBufferSizes(2048, 512);\n"
                + "  client.setClient(&plainClient, false);";
    }

    /**
     * Helpers that set the system clock before a certificate's validity dates are checked. Emitted once for every
     * program that checks a certificate, HTTPS or STARTTLS; a core whose TLS checks no dates keeps the empty default.
     */
    default String tlsClockHelpers() {
        return "";
    }

    /** Runtime setter for a caller-owned HTTPS trust anchor; unsupported cores fail closed. */
    default String httpsTrustHelpers() {
        return """
                extern "C" int32_t juno_http_set_trusted_certificate(const uint8_t*, int32_t) {
                  return 0;
                }
                extern "C" int32_t juno_http_set_spki_pins(const uint8_t*, int32_t, const uint8_t*, int32_t) {
                  return 0;
                }
                """;
    }

    /**
     * How {@code juno_panic} stops the program once its diagnostic is printed: with interrupts off, so nothing runs
     * again and a hardware watchdog, if enabled, resets the board.
     */
    default String panicHalt() {
        return "noInterrupts();\n  for (;;) {}";
    }

    /** Safe number of simultaneous HTTP transport leases; excess callers wait cooperatively. */
    default int maxConcurrentHttpRequests() {
        return 2;
    }

    /** Local client declaration used by each generated HTTPS entry point. */
    String httpsClientDeclaration();

    /**
     * The shim's {@code yield()} and delay glue, emitted ahead of {@code juno_panic}. It must provide
     * (or leave to the core) the plain {@code yield} symbol every generated loop backedge calls, and
     * define {@link #delayMillisFunction()}/{@link #delayMicrosFunction()} when those aren't core
     * symbols. May contain the {@code ${JUNO_WATCHDOG_REFRESH}} placeholder, which {@code RuntimeShim}
     * substitutes afterwards.
     */
    String yieldFunction();

    /**
     * The yield glue when a generated program enables {@code @Watchdog}. Most cores use the same glue; cores whose
     * weak Arduino {@code yield()} needs overriding can add that override only to watchdog-enabled sketches.
     */
    default String watchdogYieldFunction() {
        return yieldFunction();
    }

    /**
     * The function a single-threaded program's generated loop backedges call: the core's {@code yield()}, unless the
     * core cannot let a {@code @Watchdog} sketch override that and so feeds the watchdog through a function of its own
     * from {@link #watchdogYieldFunction()}.
     */
    default String backedgeYieldSymbol(boolean watchdog) {
        return "yield";
    }

    /** Core-specific hardware-watchdog setup for the requested timeout. */
    WatchdogRuntime watchdog(int timeoutMillis);

    /**
     * The core's {@code ParallelBus} helpers: {@code juno_parallel_bus_begin(const int32_t* pins, int32_t strobe)},
     * {@code juno_parallel_bus_write(int32_t value)} and {@code juno_parallel_bus_repeat16(int32_t value,
     * int32_t count)}, writing whole GPIO ports through the core's own pin table.
     */
    String parallelBusHelpers();

    /**
     * Core-specific SD helper implementation. Most boards use SdFat's default hardware SPI bus; a core whose shield
     * headers do not expose that bus wires its own, without introducing board checks into the backend.
     */
    String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes);

    /**
     * Core-specific {@code juno_memory_flash_used()}/{@code juno_memory_flash_capacity()}: where the program image
     * ends depends on the core's linker layout, and its limit on the board's upload size.
     */
    String flashHelpers();

    /**
     * Board-native, cryptographic random-byte provider for {@code UUID.randomUUID()}. The returned source must
     * fail closed rather than substitute Arduino's pseudorandom generator or GPIO/ADC samples.
     */
    String uuidRandomHelpers();

    /** Declares the internet clock's own SNTP socket, {@code juno_sntp_udp}, of the same type as {@link #udpDeclaration()}. */
    default String sntpUdpDeclaration() {
        return udpDeclaration().replace("juno_udp", "juno_sntp_udp");
    }

    /** The plain-HTTP client type {@code HttpClient}'s {@code http://} requests connect through. */
    default String httpClientType() {
        return "WiFiClient";
    }

    /** The type of the client {@link #httpsClientDeclaration()} declares as {@code client}. */
    default String httpsClientType() {
        return httpsClientDeclaration().replace(" client;", "").strip();
    }

    /**
     * Whether the core's thread port brings a tick that preempts generated code at any instruction (the Thumb-2
     * cores' {@code juno_preempt_tick}); otherwise the backend emits safepoints on loop backedges and method entries.
     */
    default boolean preemptsAsynchronously() {
        return true;
    }

    /**
     * Whether code generated with threads calls the core's yield on a loop backedge while no safepoint is armed, as
     * code without threads does: the ESP32 cores need it to let FreeRTOS run its own tasks. A core whose yield belongs
     * to one carrier's kernel returns {@code false}: code that may run on the other carrier must not call it.
     */
    default boolean yieldsOnUnarmedBackedges() {
        return true;
    }

    /**
     * For a core preempted at safepoints: whether a safepoint asks the port whether the slice is over
     * ({@code juno_port_slice_due}, per carrier and without the runtime lock) and its backedges never yield on their
     * own; otherwise a safepoint reads the clock and every backedge yields to the core.
     */
    default boolean asksPortForSlices() {
        return false;
    }

    /**
     * Whether a thread may leave the runtime for a blocking library call, letting the other threads run meanwhile:
     * only on a port whose every thread has a native stack of its own, which then defines the
     * {@code juno_port_native_*} hooks {@code common/native-calls.cpp} uses. Ports whose threads are continuations on
     * a shared carrier stack cannot, since another thread would run on the stack the call is still using.
     */
    default boolean releasesDuringNativeCalls() {
        return false;
    }

    /**
     * Whether, with threads on more than one carrier, a blocking library call (a TLS handshake) gives the runtime lock
     * up until it returns, so the other carrier's Java keeps running instead of stalling at its next runtime call. Only
     * for a port whose carriers already run Java at the same time, each thread on a native stack of its own, and whose
     * library tolerates two calls in flight at once; the call's carrier stays outside Java meanwhile, so a collection on
     * the other carrier scans its stack without waiting for it.
     */
    default boolean releasesLockDuringNativeCalls() {
        return false;
    }

    /** Core-specific header the thread port needs ({@code ""} when the core brings none). */
    String threadIncludes();

    /**
     * The runtime source of {@code juno_spi_write_buffer}, the write-only block transfer behind {@code Spi.write}: the
     * core's own {@code SPI.transfer}, unless the core's SPI peripheral can be fed faster directly.
     */
    default String spiWriteSource() {
        return "common/spi-write.cpp";
    }

    /**
     * The includes before the SD helpers: SdFat over the core's SPI bus, unless the core reaches its card another way
     * and its headers must come before SdFat's.
     */
    default String sdIncludes() {
        return "#include <SPI.h>\n#include <SdFat.h>\n";
    }

    /**
     * The core's half of the {@code java.lang.Thread} runtime (see {@code ThreadRuntime}): how a thread's stack
     * is created and how control moves between two threads, plus the {@code JUNO_MAX_THREADS} and
     * {@code JUNO_THREAD_STACK_BYTES} constants, sized from {@code config}.
     */
    String threadPort(ResolvedRuntimeConfig config);

    /**
     * The thread port selected for the core's carrier count. Single-carrier implementations inherit the original
     * port so their generated shim remains unchanged.
     */
    default String threadPort(ResolvedRuntimeConfig config, int carrierCount) {
        return threadPort(config);
    }

    /**
     * The BLE central names the LEGO Powered UP runtime is written against: {@code ArduinoBLE}'s device, characteristic
     * and scanner object. A core with another BLE library names its own adapter here.
     */
    record BleNames(String device, String characteristic, String central) {
        /** {@code ArduinoBLE}, the library the UNO R4 WiFi uses. */
        public static final BleNames ARDUINO_BLE = new BleNames("BLEDevice", "BLECharacteristic", "BLE");
    }

    /** The BLE central names the LEGO runtime uses on this core. */
    default BleNames bleNames() {
        return BleNames.ARDUINO_BLE;
    }

    /** Whether {@code BluetoothLe.scan} hears a device's every advertisement, or only its first and its scan response. */
    default boolean bleScansWithDuplicates() {
        return true;
    }

    /**
     * The header of this core's own color display panel, or empty for the M5Stack Cardputer's, which the shim reaches
     * through the {@code M5Cardputer} library.
     */
    default Optional<String> displayPanelIncludes() {
        return Optional.empty();
    }

    /**
     * This core's own color display panel: the {@code juno_m5_display_*} functions the display intrinsics call, or
     * empty for the M5Stack Cardputer's. A core that has one supports no other {@code M5_DEVICE} intrinsic.
     */
    default Optional<String> displayPanelHelpers() {
        return Optional.empty();
    }

    /** Core-specific headers of the camera driver; only a core whose board declares {@code CAMERA} provides them. */
    default String cameraIncludes() {
        throw new IllegalStateException("This core has no camera; the linker should have rejected MCU.getCamera");
    }

    /** Core-specific implementation of the camera intrinsics, emitted only for a program that uses them. */
    default String cameraHelpers() {
        throw new IllegalStateException("This core has no camera; the linker should have rejected MCU.getCamera");
    }

    /** Headers of the core's USB host library, emitted only for a program that uses {@code NativeUsbHost}. */
    default String usbHostIncludes() {
        throw new IllegalStateException("This core has no USB host port; the linker should have rejected it");
    }

    /** Core-specific implementation of the USB host intrinsics, emitted only for a program that uses them. */
    default String usbHostHelpers() {
        throw new IllegalStateException("This core has no USB host port; the linker should have rejected it");
    }

    /** Core-specific explicit PSRAM buffer helpers; only ESP32-family cores provide them. */
    default String psramHelpers() {
        throw new IllegalStateException("This core has no supported PSRAM service; the linker should have rejected it");
    }

    /** Header required by the core-specific external model-memory helpers. */
    default String psramIncludes() {
        return "#include <esp_heap_caps.h>\n";
    }

    /** The JLM1 engine's int8 row kernels over the PSRAM service; only ESP32-family cores provide them. */
    default String languageModelHelpers() {
        throw new IllegalStateException("This core has no PSRAM for a language model; the linker should have rejected it");
    }

    /** The code that starts a radio fitted as an add-on, before the Wi-Fi and Bluetooth LE helpers that call it. */
    default String radioAddOnHelpers() {
        return "";
    }

    /** Core-specific headers of the BLE central. */
    default String bleIncludes() {
        return "#include <ArduinoBLE.h>\n";
    }

    /** Core-specific adapter the LEGO runtime calls, emitted before it; empty when the core provides ArduinoBLE itself. */
    default String bleHelpers() {
        return "";
    }

    /**
     * Core-specific {@code juno_ble_advertise}/{@code juno_ble_stop_advertising} over the core's BLE adapter, emitted
     * after the BLE central; the ESP32-family cores and the Portenta's Mbed core provide them.
     */
    default String bleAdvertiserHelpers() {
        throw new IllegalStateException("This core cannot broadcast a BLE advertisement; the linker should have rejected it");
    }

    /** Core-specific headers of the BLE HID keyboard; only the ESP32-family cores provide one. */
    default String bleKeyboardIncludes() {
        throw new IllegalStateException("This core has no BLE HID keyboard; the linker should have rejected it");
    }

    /** Core-specific BLE HID keyboard behind the {@code juno_ble_keyboard_*} bindings; only the ESP32-family cores. */
    default String bleKeyboardHelpers() {
        throw new IllegalStateException("This core has no BLE HID keyboard; the linker should have rejected it");
    }

    /** Core-specific headers of the BLE input-device host; only the CoreP4X's and the UNO Q's cores provide one. */
    default String bleHidHostIncludes() {
        throw new IllegalStateException("This core cannot host a BLE input device; the linker should have rejected it");
    }

    /**
     * Core-specific BLE input-device host behind the {@code juno_ble_hid_host_*} bindings; only the CoreP4X's and the
     * UNO Q's cores.
     */
    default String bleHidHostHelpers() {
        throw new IllegalStateException("This core cannot host a BLE input device; the linker should have rejected it");
    }

    /** Core-specific headers of the over-the-air firmware updater; only the ESP32-family cores provide one. */
    default String otaIncludes() {
        throw new IllegalStateException("This core has no OTA firmware updater; the linker should have rejected it");
    }

    /** Core-specific OTA firmware updater behind the {@code juno_ota_*} bindings; the ESP32-family and Mbed cores. */
    default String otaHelpers() {
        throw new IllegalStateException("This core has no OTA firmware updater; the linker should have rejected it");
    }

    /**
     * Statements that select the primary {@code Wire} bus's pins before {@code Wire.begin()}, each followed by a newline
     * and two-space indent; empty when the core's default pins are the board's I2C pins.
     */
    default String i2cPinSetup() {
        return "";
    }

    /** The Arduino {@code TwoWire} instance used by Juno's primary I2C API. */
    default String i2cBus() {
        return "Wire";
    }

    /**
     * The core's numbered I2C instances, index n naming its Wire n, behind {@code NativeI2cBus}; an empty name marks a
     * number the core lacks. Most cores have only {@code Wire}.
     */
    default List<String> i2cBuses() {
        return List.of("Wire");
    }

    /**
     * The core's numbered hardware serial ports, index n naming its {@code Serial n}, behind {@code NativeUart}; an
     * empty name marks a number the core lacks or that Juno's own {@code Serial} console holds. None by default.
     */
    default List<String> uartPorts() {
        return List.of();
    }

    /**
     * The statement that opens {@code port} at {@code baud} on the RX and TX pins {@code rx} and {@code tx}, all in
     * scope where it runs. A core whose serial ports have fixed pins ignores them, as this default does.
     */
    default String uartBeginOnPins() {
        return "port.begin(static_cast<unsigned long>(baud));";
    }

    /** Whether this core targets the Portenta H7 variant with an onboard NXP SE050C2. */
    default boolean hasSe050C2() {
        return false;
    }

    /**
     * Whether this core keeps named secrets in the board's own non-volatile storage, which the ESP32-family cores do
     * and no other core does: they have NVS and no secure element.
     */
    default boolean hasNvs() {
        return false;
    }

    /** Core-specific named-secret storage in NVS; only the ESP32-family cores provide it. */
    default String nvsHelpers() {
        throw new IllegalStateException("This core has no NVS secret store; the linker should have rejected it");
    }

    /** The gateway calls and non-secure start-up of the Pico 2 W's TrustZone store; only the RP2350 core has it. */
    default String trustZoneHelpers() {
        throw new IllegalStateException("This core has no TrustZone secret store; the linker should have rejected it");
    }

    /** Core-specific headers of the USB HID mouse: the optional {@code Mouse} library by default. */
    default String mouseIncludes() {
        return "#include <Mouse.h>\n";
    }

    /**
     * Core-specific {@code Mouse} object the shared {@code juno_mouse_*} bindings call, emitted before them; empty when
     * the core's {@code Mouse} library provides it.
     */
    default String mouseHelpers() {
        return "";
    }

    /**
     * The C expression that turns the Java pin number {@code pin} into the core's, for the {@code pulseIn} helper a
     * program that uses {@code Gpio.pulseIn} gets: the number itself, unless the core translates its pins as its other
     * GPIO wrappers do.
     */
    default String pulseInPin() {
        return "static_cast<uint8_t>(pin)";
    }
}
