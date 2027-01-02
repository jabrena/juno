package io.github.jabrena.juno.board;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.hardware.BoardModel;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A Juno compilation target, resolved from the entry-point class's {@code @Board} annotation (see
 * {@code io.github.jabrena.juno.annotations.Board}). {@code @Board} may declare more than one board;
 * {@link #id()}/{@link #fromId} is how a build picks
 * one of them explicitly (the standalone CLI's {@code --board} option, the Maven plugin's
 * {@code -Djuno.board} property).
 *
 * @since 0.1.0
 */
public enum Board {
    /**
     * The classic ATmega328P UNO: basic GPIO, serial and shield APIs within its 2 KB of SRAM, and bounded {@code java.math}
     * support within its 1 KiB arena. It has no onboard radio and no network support, so {@code MCU.getWifi()},
     * {@code Udp}, {@code Tcp}, plain-HTTP {@code HttpClient} and the SNTP clock are rejected.
     */
    UNO_R3("io/github/jabrena/juno/annotations/ArduinoUnoR3Board", "arduino-uno-r3", "UNO R3", "arduino:avr:uno",
            ArduinoCore.CLASSIC_AVR, UnoGeneration.R3, new BoardMemoryProfile(2048, 1024, 1024, 512, 512, MemoryAuthority.LINKER, OptionalInt.empty()), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.BIG_NUMBERS,
                    Capability.WATCHDOG)),
    UNO_R4_WIFI("io/github/jabrena/juno/annotations/ArduinoUnoR4WiFiBoard", "arduino-uno-r4-wifi", "UNO R4 WiFi",
            "arduino:renesas_uno:unor4wifi", ArduinoCore.RENESAS_UNO, UnoGeneration.R4, new BoardMemoryProfile(32768, 8192, 25736, 2048, 8192, MemoryAuthority.LINKER, OptionalInt.empty()), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY, Capability.LED_MATRIX, Capability.DISPLAY, Capability.WIFI, Capability.ONBOARD_WIFI,
                    Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT,
                    Capability.TLS_EMAIL,
                    Capability.HTTP_SERVER, Capability.SMTP_STARTTLS, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.WATCHDOG,
                    Capability.USB_HID, Capability.STRUCTURED_CONCURRENCY, Capability.BIG_NUMBERS, Capability.DOUBLE_MATH)),
    /**
     * The ESP32-S3 Nano: GPIO, delays, USB serial, SPI SD cards, the onboard Wi-Fi of its NORA-W106 module (station and
     * access-point modes, with UDP and SNTP), plain HTTP and HTTPS requests (checked against Mozilla's root
     * certificates), an HTTP and HTTPS server on station Wi-Fi, email over implicit TLS and STARTTLS (SMTP and
     * POP3), Bluetooth LE for {@code RemotePoweredUpHub} and as a HID keyboard, the hardware random-number generator behind
     * {@code UUID.randomUUID()}, {@code java.math}, the double-precision libm its newlib toolchain ships,
     * structured concurrency over FreeRTOS tasks, and a USB HID mouse through the core's TinyUSB stack, sharing the
     * USB port with the serial console; the other optional capabilities are not wired to its core yet.
     */
    NANO_ESP32("io/github/jabrena/juno/annotations/ArduinoNanoEsp32Board", "arduino-nano-esp32", "Nano ESP32",
            "arduino:esp32:nano_nora", ArduinoCore.ESP32, NanoFamily.NANO_ESP32, new BoardMemoryProfile(327680, 65536, 296840, 8192, 32768, MemoryAuthority.RUNTIME_HEAP, OptionalInt.of(8 * 1024 * 1024)), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY, Capability.WIFI, Capability.WIFI_ACCESS_POINT,
                    Capability.ONBOARD_WIFI, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT, Capability.HTTP_SERVER,
                    Capability.HTTPS_SERVER, Capability.TLS_EMAIL, Capability.SMTP_STARTTLS, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.BLUETOOTH_HID, Capability.BLUETOOTH_ADVERTISING,
                    Capability.BIG_NUMBERS, Capability.DOUBLE_MATH, Capability.STRUCTURED_CONCURRENCY,
                    Capability.WATCHDOG, Capability.USB_HID, Capability.PSRAM, Capability.EXTERNAL_ARRAYS)),
    /**
     * AI Thinker ESP32-CAM: the original ESP32 with the OV2640 camera, GPIO33 status LED and GPIO4 flash LED. The
     * Juno exposes its GPIO, serial, onboard Wi-Fi (station and access-point modes), Bluetooth LE for
     * {@code RemotePoweredUpHub}, microSD socket and OV2640 camera as JPEG frames through {@code MCU.getCamera()}.
     * The ESP32 hardware TLS, task watchdog, random-number generator and double-precision libm are also available.
     */
    AI_THINKER_ESP32_CAM("io/github/jabrena/juno/annotations/AiThinkerEsp32CamBoard", "ai-thinker-esp32-cam",
            "AI Thinker ESP32-CAM", "esp32:esp32:esp32cam", ArduinoCore.ESP32_CAM, Esp32Family.AI_THINKER_ESP32_CAM, new BoardMemoryProfile(327680, 65536, 305216, 8192, 32768, MemoryAuthority.RUNTIME_HEAP, OptionalInt.of(4 * 1024 * 1024)), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.BIG_NUMBERS, Capability.WIFI, Capability.ONBOARD_WIFI,
                    Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.BLUETOOTH_HID, Capability.BLUETOOTH_ADVERTISING, Capability.CAMERA, Capability.PSRAM, Capability.HTTP_SERVER,
                    Capability.STRUCTURED_CONCURRENCY, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT,
                    Capability.WIFI_ACCESS_POINT, Capability.HTTPS_SERVER, Capability.TLS_EMAIL, Capability.SMTP_STARTTLS,
                    Capability.WATCHDOG, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY, Capability.DOUBLE_MATH,
                    Capability.ONBOARD_SD_CARD), OptionalInt.of(13)),
    /**
     * M5Stack Cardputer: ESP32-S3 support for USB serial and HID, GPIO, SD storage, onboard Wi-Fi, plain HTTP and
     * HTTPS clients, an HTTP and HTTPS server, arbitrary-precision numbers, color display, keyboard, speaker, and
     * battery, Bluetooth LE as a central and as a HID keyboard, the ESP32 task watchdog behind {@code @Watchdog}, and
     * over-the-air firmware updates.
     */
    M5_CARDPUTER("io/github/jabrena/juno/annotations/M5StackCardputerBoard", "m5stack-cardputer", "M5Stack Cardputer",
            "m5stack:esp32:m5stack_cardputer:USBMode=default,CDCOnBoot=cdc,UploadMode=cdc", ArduinoCore.M5STACK_ESP32,
            M5StackFamily.CARDPUTER_ADV, new BoardMemoryProfile(327680, 65536, 273408, 8192, 32768, MemoryAuthority.RUNTIME_HEAP, OptionalInt.empty()), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY, Capability.WIFI, Capability.ONBOARD_WIFI, Capability.WIFI_ACCESS_POINT,
                    Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT, Capability.HTTP_SERVER, Capability.HTTPS_SERVER,
                    Capability.BIG_NUMBERS, Capability.DISPLAY, Capability.M5_DISPLAY, Capability.M5_KEYBOARD, Capability.M5_AUDIO,
                    Capability.M5_BATTERY, Capability.M5_INTERNAL_I2C, Capability.WATCHDOG, Capability.STRUCTURED_CONCURRENCY, Capability.DOUBLE_MATH, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.BLUETOOTH_HID, Capability.BLUETOOTH_ADVERTISING,
                    Capability.TLS_EMAIL, Capability.USB_HID, Capability.ONBOARD_SD_CARD, Capability.OTA), OptionalInt.of(12)),
    /**
     * M5Stack Chain Captain: an ESP32-S3R8 with 8 MB of OPI PSRAM, M5Unified display, audio, microphone, battery, IMU,
     * RTC and Wi-Fi support.
     */
    M5_CHAIN_CAPTAIN("io/github/jabrena/juno/annotations/M5StackChainCaptainBoard", "m5stack-chain-captain",
            "M5Stack Chain Captain", "m5stack:esp32:m5stack_chain_captain", ArduinoCore.M5STACK_CHAIN_CAPTAIN,
            M5StackFamily.CHAIN_CAPTAIN,
            new BoardMemoryProfile(327680, 65536, 273408, 8192, 32768, MemoryAuthority.RUNTIME_HEAP,
                    OptionalInt.of(8 * 1024 * 1024)),
            EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY,
                    Capability.WIFI, Capability.ONBOARD_WIFI, Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT,
                    Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT, Capability.HTTP_SERVER,
                    Capability.HTTPS_SERVER, Capability.BIG_NUMBERS, Capability.DISPLAY, Capability.M5_DISPLAY,
                    Capability.PSRAM, Capability.EXTERNAL_ARRAYS,
                    Capability.M5_AUDIO, Capability.M5_MICROPHONE, Capability.M5_BATTERY, Capability.M5_INTERNAL_I2C,
                    Capability.ONBOARD_IMU, Capability.ONBOARD_RTC, Capability.WATCHDOG,
                    Capability.STRUCTURED_CONCURRENCY, Capability.DOUBLE_MATH, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN,
                    Capability.BLUETOOTH_HID, Capability.BLUETOOTH_ADVERTISING, Capability.TLS_EMAIL, Capability.USB_HID, Capability.OTA)),
    /**
     * Raspberry Pi Pico 2 W: the RP2350's Cortex-M33 on Earle Philhower's arduino-pico core, reached through
     * {@code MCU} on the Pico 2 W. It runs GPIO, delays, USB serial, {@code java.math} and the onboard CYW43439 Wi-Fi
     * (station and access point, with UDP, TCP sockets and SNTP); its built-in LED sits on that radio chip, which the
     * core drives as pin 64. HTTPS, TLS email and Bluetooth LE use the arduino-pico libraries; the board also exposes
     * the hardware watchdog, the shared Thumb-2 thread port, double-precision math, USB HID and the Grove Shield's
     * UART/SPI socket map.
     */
    PICO_2_W("io/github/jabrena/juno/annotations/RaspberryPico2WifiBoard", "raspberry-pi-pico-2-w",
            "Raspberry Pi Pico 2 W", "rp2040:rp2040:rpipico2w:ipbtstack=ipv4btcble", ArduinoCore.RP2350, PicoFamily.PICO_2, new BoardMemoryProfile(524288, 65536, 436176, 4096, 16384, MemoryAuthority.RUNTIME_HEAP, OptionalInt.empty()), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.BIG_NUMBERS, Capability.WIFI, Capability.ONBOARD_WIFI,
                    Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT, Capability.TLS_EMAIL,
                    Capability.HTTP_SERVER, Capability.HTTPS_SERVER, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.WATCHDOG,
                    Capability.USB_HID, Capability.STRUCTURED_CONCURRENCY, Capability.DOUBLE_MATH, Capability.UUID_RANDOM)),
    /** Arduino Portenta H7's Cortex-M7 running the M7 image through the Arduino Mbed core. */
    PORTENTA_H7("io/github/jabrena/juno/annotations/ArduinoPortentaH7Board", "arduino-portenta-h7", "Portenta H7",
            "arduino:mbed_portenta:envie_m7", ArduinoCore.MBED_PORTENTA, MbedFamily.PORTENTA_H7,
            new BoardMemoryProfile(1024 * 1024, 65536, 917504, 8192, 32768, MemoryAuthority.RUNTIME_HEAP,
                    OptionalInt.of(8 * 1024 * 1024)), EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM,
                    Capability.SECURE_ENTROPY, Capability.WIFI, Capability.ONBOARD_WIFI,
                    Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT,
                    Capability.HTTP_SERVER, Capability.HTTPS_SERVER, Capability.TLS_EMAIL, Capability.SMTP_STARTTLS,
                    Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.USB_HID, Capability.WATCHDOG, Capability.BIG_NUMBERS,
                    Capability.DOUBLE_MATH, Capability.STRUCTURED_CONCURRENCY, Capability.PSRAM, Capability.EXTERNAL_ARRAYS,
                    Capability.USB_HOST, Capability.OTA, Capability.BLUETOOTH_ADVERTISING)),
    /**
     * LILYGO T-Display-S3: an ESP32-S3 with 8 MB of PSRAM, a 1.9" 320x170 ST7789 panel on an 8-bit parallel bus, drawn
     * through {@code MCU.getDisplay()} in landscape, and two buttons (BOOT on GPIO0, KEY on GPIO14) read through
     * {@code MCU.getButtons()}. It also runs GPIO, USB serial, the onboard Wi-Fi (station and access point), plain HTTP
     * and HTTPS clients, an HTTP and HTTPS server, Bluetooth LE, {@code java.math}, double-precision math, structured
     * concurrency, the task watchdog and over-the-air firmware updates through Espressif's ESP32 core.
     */
    LILYGO_T_DISPLAY_S3("io/github/jabrena/juno/annotations/LilygoTDisplayS3Board", "lilygo-t-display-s3",
            "LILYGO T-Display-S3", "esp32:esp32:lilygo_t_display_s3", ArduinoCore.ESP32_S3,
            Esp32Family.LILYGO_T_DISPLAY_S3, new BoardMemoryProfile(327680, 65536, 273408, 8192, 32768,
                    MemoryAuthority.RUNTIME_HEAP, OptionalInt.of(8 * 1024 * 1024)),
            EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY,
                    Capability.WIFI, Capability.ONBOARD_WIFI, Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT,
                    Capability.HTTPS_CLIENT, Capability.JSON, Capability.JDK_HTTP_CLIENT, Capability.HTTP_SERVER,
                    Capability.HTTPS_SERVER, Capability.TLS_EMAIL, Capability.SMTP_STARTTLS, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN, Capability.BLUETOOTH_HID, Capability.BLUETOOTH_ADVERTISING,
                    Capability.BIG_NUMBERS, Capability.DOUBLE_MATH, Capability.STRUCTURED_CONCURRENCY,
                    Capability.WATCHDOG, Capability.USB_HID, Capability.DISPLAY, Capability.M5_DISPLAY, Capability.PSRAM,
                    Capability.EXTERNAL_ARRAYS, Capability.OTA)),
    /**
     * The UNO Q's STM32U585 (Cortex-M33) under Zephyr, beside a Linux processor Juno does not run on: GPIO, delays, USB
     * serial, the 13-column LED matrix, SPI SD cards, {@code java.math}, double-precision math, the hardware
     * random-number generator and structured concurrency. The network is Linux's: TCP and UDP sockets, the HTTP server and
     * the HTTP and HTTPS clients reach it through {@code Arduino_RouterBridge}, while Linux chooses the Wi-Fi network,
     * so a program can neither scan nor open an access point. Linux also does the HTTPS client's TLS; the HTTPS
     * server's runs on the microcontroller, with BearSSL. Bluetooth LE takes Linux's radio over while a program uses it:
     * it scans, connects as a central and reads input devices.
     *
     * <p>The sketch is linked statically, so its code runs from flash as on every other board. The core's default,
     * dynamic linking, loads the code into the same 256 KB of RAM as the arena, and a program that leaves too little
     * RAM free there hangs at boot without a message.
     */
    UNO_Q("io/github/jabrena/juno/annotations/ArduinoUnoQBoard", "arduino-uno-q", "UNO Q",
            "arduino:zephyr:unoq:link_mode=static", ArduinoCore.ZEPHYR, UnoGeneration.Q,
            new BoardMemoryProfile(262144, 65536, 226928, 4096, 16384, MemoryAuthority.LINKER, OptionalInt.empty()),
            EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY,
                    Capability.LED_MATRIX, Capability.DISPLAY, Capability.WIFI, Capability.ONBOARD_WIFI,
                    Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JDK_HTTP_CLIENT, Capability.HTTP_SERVER,
                    Capability.HTTPS_SERVER, Capability.JSON, Capability.BLUETOOTH_LE, Capability.BLUETOOTH_SCAN,
                    Capability.BLUETOOTH_HID_HOST, Capability.STRUCTURED_CONCURRENCY, Capability.BIG_NUMBERS,
                    Capability.DOUBLE_MATH)),
    /**
     * M5Stack CoreP4X: an ESP32-P4, whose two cores are RISC-V, with 32 MB of PSRAM. It runs GPIO, delays, USB serial,
     * {@code java.math}, double-precision math, the hardware random-number generator, the task watchdog and structured
     * concurrency on both cores. Its touch display, speaker, two microphones, battery, IMU, real-time clock and microSD
     * socket go through M5Unified. The ESP32-P4 has no radio, so the board alone has no network: Wi-Fi comes
     * from the Stamp-AddOn C6, and only a program that uses it may use the network. Its Bluetooth LE scans and reads
     * input devices.
     */
    M5_CORE_P4X("io/github/jabrena/juno/annotations/M5StackCoreP4xBoard", "m5stack-core-p4x", "M5Stack CoreP4X",
            "m5stack:esp32:m5stack_corep4x:FlashSize=16M,PartitionScheme=default_8MB", ArduinoCore.M5STACK_ESP32_P4,
            M5StackFamily.CORE_P4X,
            new BoardMemoryProfile(327680, 65536, 273408, 8192, 32768, MemoryAuthority.RUNTIME_HEAP,
                    OptionalInt.of(32 * 1024 * 1024)),
            EnumSet.of(Capability.CLASS_INHERITANCE, Capability.UUID_RANDOM, Capability.SECURE_ENTROPY,
                    Capability.JSON, Capability.STRUCTURED_CONCURRENCY, Capability.BIG_NUMBERS,
                    Capability.DOUBLE_MATH, Capability.WATCHDOG, Capability.PSRAM, Capability.EXTERNAL_ARRAYS,
                    Capability.DISPLAY, Capability.M5_DISPLAY, Capability.TOUCH_SCREEN, Capability.M5_AUDIO,
                    Capability.M5_MICROPHONE, Capability.M5_BATTERY, Capability.M5_INTERNAL_I2C,
                    Capability.ONBOARD_IMU, Capability.ONBOARD_RTC, Capability.ONBOARD_SD_CARD,
                    Capability.STAMP_ADD_ON_C6, Capability.OTA),
            OptionalInt.of(50));

    /** What the CoreP4X can also do in a program that uses the Stamp-AddOn C6: see {@link #supportsWithAddOn}. */
    private static final Set<Capability> STAMP_ADD_ON_C6_CAPABILITIES = Set.copyOf(EnumSet.of(Capability.WIFI,
            Capability.WIFI_ACCESS_POINT, Capability.HTTP_CLIENT, Capability.HTTPS_CLIENT, Capability.JDK_HTTP_CLIENT,
            Capability.HTTP_SERVER, Capability.HTTPS_SERVER, Capability.TLS_EMAIL, Capability.SMTP_STARTTLS,
            Capability.BLUETOOTH_SCAN, Capability.BLUETOOTH_HID_HOST));

    private final String apiClassName;
    private final String id;
    private final String displayName;
    private final String fqbn;
    private final ArduinoCore core;
    @SuppressWarnings("ImmutableEnumChecker") // Every BoardFamily implementation is an enum.
    private final BoardFamily family;
    @SuppressWarnings("ImmutableEnumChecker") // A record of primitives, an enum and an OptionalInt: immutable.
    private final BoardMemoryProfile memoryProfile;
    @SuppressWarnings("ImmutableEnumChecker") // Set.copyOf in the constructor makes it unmodifiable
    private final Set<Capability> capabilities;
    private final OptionalInt onboardSdChipSelect;

    Board(String apiClassName, String id, String displayName, String fqbn, ArduinoCore core,
          BoardFamily family, BoardMemoryProfile memoryProfile, Set<Capability> capabilities) {
        this(apiClassName, id, displayName, fqbn, core, family, memoryProfile, capabilities, OptionalInt.empty());
    }

    Board(String apiClassName, String id, String displayName, String fqbn, ArduinoCore core,
          BoardFamily family, BoardMemoryProfile memoryProfile, Set<Capability> capabilities,
          OptionalInt onboardSdChipSelect) {
        this.apiClassName = apiClassName;
        this.id = id;
        this.displayName = displayName;
        this.fqbn = fqbn;
        this.core = core;
        this.family = family;
        this.memoryProfile = memoryProfile;
        this.capabilities = Set.copyOf(capabilities);
        this.onboardSdChipSelect = onboardSdChipSelect;
    }

    /** {@code apiClassName} is a JVM-internal name, e.g. {@code io/github/jabrena/juno/annotations/ArduinoUnoR4WiFiBoard}. */
    public static Board fromApiClassName(String apiClassName) {
        for (Board board : values()) {
            if (board.apiClassName.equals(apiClassName)) {
                return board;
            }
        }
        throw new CompileException("Unsupported @Board target: " + apiClassName.replace('/', '.')
                + "; supported boards are "
                + Arrays.stream(values()).map(Board::annotationArgument)
                        .map(argument -> argument.substring(0, argument.length() - ".class".length()))
                        .collect(Collectors.joining(", ")));
    }

    /**
     * Resolves the user-facing id passed to {@code --board}/{@code -Djuno.board} (e.g.
     * {@code "arduino-uno-r4-wifi"}), case-insensitively.
     */
    public static Board fromId(String id) {
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (Board board : values()) {
            if (board.id.equals(normalized)) {
                return board;
            }
        }
        throw new CompileException("Unknown board '" + id + "'; supported boards are "
                + Arrays.stream(values()).map(Board::id).collect(Collectors.joining(", ")));
    }

    /** The user-facing id passed to {@code --board}/{@code -Djuno.board}, e.g. {@code "arduino-uno-r4-wifi"}. */
    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String fqbn() {
        return fqbn;
    }

    /**
     * The {@code BoardModel} constant a program compiled for this board sees from {@code MCU.getBoardModel()}. The
     * names match one for one, which {@code BoardModelMappingTest} keeps true.
     */
    public BoardModel boardModel() {
        return BoardModel.valueOf(name());
    }

    /** The compiler's current, explicitly classified TLS properties for this board. */
    public TlsCapabilities tlsCapabilities() {
        return switch (this) {
            case UNO_R3 -> TlsCapabilities.unavailable();
            case UNO_Q -> new TlsCapabilities("Go crypto/tls in the board's Linux router",
                    TlsCapabilities.TlsVersion.TLS_1_2, TlsCapabilities.TlsVersion.TLS_1_3,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.TrustAnchors.CUSTOM_SUPPORTED,
                    TlsCapabilities.ClientCertificates.UNSUPPORTED, "linux-system-roots", "unknown");
            case UNO_R4_WIFI -> new TlsCapabilities("ESP32-S3 Wi-Fi coprocessor", TlsCapabilities.TlsVersion.TLS_1_2,
                    TlsCapabilities.TlsVersion.UNKNOWN, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.TrustAnchors.CUSTOM_SUPPORTED, TlsCapabilities.ClientCertificates.UNKNOWN,
                    "wifis3-native", "unknown");
            case NANO_ESP32, AI_THINKER_ESP32_CAM, M5_CARDPUTER, M5_CHAIN_CAPTAIN, LILYGO_T_DISPLAY_S3, M5_CORE_P4X -> new TlsCapabilities("ESP32 TLS client",
                    TlsCapabilities.TlsVersion.TLS_1_2, TlsCapabilities.TlsVersion.TLS_1_2,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.TrustAnchors.CUSTOM_SUPPORTED,
                    TlsCapabilities.ClientCertificates.UNKNOWN, "mozilla-root-bundle",
                    "sha256:796f1389bfea13c0ed78f663b765baaff54a508e5483786bd6ece73c5e3e3cbe");
            case PICO_2_W -> new TlsCapabilities("BearSSL secure client", TlsCapabilities.TlsVersion.TLS_1_2,
                    TlsCapabilities.TlsVersion.TLS_1_2, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.TrustAnchors.CUSTOM_SUPPORTED, TlsCapabilities.ClientCertificates.UNKNOWN,
                    "arduino-pico-native",
                    "sha256:796f1389bfea13c0ed78f663b765baaff54a508e5483786bd6ece73c5e3e3cbe");
            case PORTENTA_H7 -> new TlsCapabilities("Mbed TLS", TlsCapabilities.TlsVersion.TLS_1_2,
                    TlsCapabilities.TlsVersion.TLS_1_2, TlsCapabilities.Assurance.NATIVE_DEPENDENT,
                    TlsCapabilities.Assurance.NATIVE_DEPENDENT, TlsCapabilities.Assurance.GUARANTEED,
                    TlsCapabilities.TrustAnchors.BUNDLED_ROOTS, TlsCapabilities.ClientCertificates.UNKNOWN,
                    "portenta-shared-roots", "unknown");
        };
    }

    /** The Arduino core this board's sketches are built with, which decides how generated code calls into it. */
    public ArduinoCore core() {
        return core;
    }

    /** The memory budget this board's arena and stacks are checked against. */
    public BoardMemoryProfile memoryProfile() {
        return memoryProfile;
    }

    /** The physical family this board belongs to. */
    public BoardFamily family() {
        return family;
    }

    /**
     * The UNO generation (R3 or R4), or an empty value for boards outside the UNO family.
     */
    public Optional<UnoGeneration> unoGeneration() {
        return family instanceof UnoGeneration generation ? Optional.of(generation) : Optional.empty();
    }

    public boolean supports(Capability capability) {
        return capabilities.contains(capability);
    }

    /**
     * Whether this board provides {@code capability} by itself or through its radio add-on, the CoreP4X's Stamp-AddOn
     * C6. The linker only counts the add-on in a program that uses it.
     */
    public boolean supportsWithAddOn(Capability capability) {
        return supports(capability)
                || (supports(Capability.STAMP_ADD_ON_C6) && STAMP_ADD_ON_C6_CAPABILITIES.contains(capability));
    }

    /** The GPIO the onboard microSD socket's chip select is wired to, or empty for a board without that socket. */
    public OptionalInt onboardSdChipSelect() {
        return onboardSdChipSelect;
    }

    /**
     * Whether this board's USB-serial adapter drives its reset and boot-mode pins from the port's DTR and RTS lines:
     * the AI Thinker ESP32-CAM's generic adapter wires them to EN and GPIO0, so a serial monitor that asserts them, as
     * Arduino CLI does by default, holds the chip in reset or download mode and the program never runs. Boards with
     * native USB, or the UNO R3's one-shot DTR reset, are unaffected.
     */
    public boolean resetsThroughSerialControlLines() {
        return family == Esp32Family.AI_THINKER_ESP32_CAM;
    }

    /** The {@code @Board} annotation argument selecting this board, e.g. {@code ArduinoUnoR4WiFiBoard.class}. */
    public String annotationArgument() {
        return apiClassName.substring(apiClassName.lastIndexOf('/') + 1) + ".class";
    }
}
