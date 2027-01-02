package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.runtime.RuntimeSource;
import io.github.jabrena.juno.backend.runtime.ShimLibraries;
import io.github.jabrena.juno.backend.runtime.ThreadRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.backend.runtime.spi.WatchdogRuntime;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.board.ArduinoCore;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Arduino ESP32-family core. {@code delay()}/{@code delayMicroseconds()} and {@code yield()} are
 * plain C symbols the assembly calls directly. The board builds with {@code BOARD_HAS_PIN_REMAP}, which turns
 * {@code pinMode}/{@code digitalWrite} and friends into macros translating the printed pin number ({@code D13}) to
 * the ESP32-S3 GPIO number (48); the real symbols take GPIO numbers, so the assembly reaches them through
 * {@code juno_*} wrappers compiled with the macros in effect. Threads are FreeRTOS tasks handing a baton (see
 * {@link ThreadRuntime#esp32Port}). SD cards use the shared SdFat helpers; the AI Thinker ESP32-CAM selects its
 * onboard socket's SPI pins explicitly, while the other ESP32 boards use their core defaults. The USB HID mouse is
 * the core's {@code USBHIDMouse} rather than the {@code Mouse} library. A capability the board does not declare is
 * not wired to this core and fails at compile time.
 *
 * @since 0.1.0
 */
@SuppressWarnings("PMD.CyclomaticComplexity")
final class Esp32CoreRuntime implements CoreRuntime {
    private static final Map<String, String> PIN_REMAP_WRAPPERS = Map.of(
            "pinMode", "juno_pin_mode",
            "digitalWrite", "juno_digital_write",
            "digitalRead", "juno_digital_read",
            "analogRead", "juno_analog_read",
            "analogWrite", "juno_analog_write");

    private final RuntimeSource runtimeSource = new RuntimeSource();
    private final ShimLibraries shimLibraries = new ShimLibraries();
    private final ThreadRuntime threadRuntime = new ThreadRuntime();
    private final ArduinoCore core;

    /** @param core the ESP32 core this runtime serves: {@link ArduinoCore#ESP32} or {@link ArduinoCore#M5STACK_ESP32} */
    Esp32CoreRuntime(ArduinoCore core) {
        this.core = core;
    }

    @Override
    public int carrierCount() {
        return core.carrierCount();
    }

    /** Whether this core's chip is RISC-V (the ESP32-P4) rather than Xtensa; both run the same ESP-IDF and FreeRTOS. */
    private boolean riscv() {
        return core.architecture() == Architecture.RISCV32;
    }

    /**
     * Xtensa keeps a caller's registers in the windowed register file: spill every window onto the stack. RISC-V has
     * ordinary callee-saved registers, which the compiler saves for the default statement.
     */
    @Override
    public String registerSpill() {
        return riscv() ? CoreRuntime.super.registerSpill() : "xthal_window_spill();";
    }

    @Override
    public String registerSpillDeclaration() {
        return riscv() ? "" : "extern \"C\" void xthal_window_spill(void);\n";
    }

    @Override
    public String runtimeLock() {
        return """
                // Recursive lock shared by both Java carriers. Blocking scheduler/device paths release it before parking.
                // Its owner is a FreeRTOS task, not a core: every thread slot is its own task, and several share a
                // core, so a core as owner let one slot's task take or drop a hold another slot's task still counted
                // on, and a task parked holding the lock deadlocked the other core (#635).
                static portMUX_TYPE juno_runtime_mux = portMUX_INITIALIZER_UNLOCKED;
                static volatile uintptr_t juno_runtime_owner = 0u;
                static volatile uint32_t juno_runtime_depth = 0u;

                static inline uintptr_t juno_runtime_self() {
                  return reinterpret_cast<uintptr_t>(xTaskGetCurrentTaskHandle());
                }

                extern "C" bool juno_runtime_owned() {
                  return juno_runtime_owner == juno_runtime_self();
                }

                // The task the lock is kept for, or 0: a thread that polls in a loop (a monitor another thread holds)
                // takes the lock again right after releasing it, and would keep the monitor's owner, which has to
                // take it too, waiting for good.
                static volatile uintptr_t juno_runtime_reserved = 0u;
                static constexpr uint32_t JUNO_RUNTIME_PATIENCE = 32u;

                // A waiter yields to the tasks of its own priority on its core, and once it has waited a tick it
                // sleeps a tick at a time instead, so a lock held for long never starves the core's idle task into a
                // watchdog reset. After some failed tries it reserves the lock, unless another waiter has already.
                extern "C" void juno_runtime_enter() {
                  uintptr_t owner = juno_runtime_self();
                  TickType_t waitStart = 0u;
                  bool waiting = false;
                  uint32_t tries = 0u;
                  for (;;) {
                    portENTER_CRITICAL(&juno_runtime_mux);
                    if (juno_runtime_owner == owner || (juno_runtime_owner == 0u
                        && (juno_runtime_reserved == 0u || juno_runtime_reserved == owner))) {
                      if (juno_runtime_reserved == owner) juno_runtime_reserved = 0u;
                      juno_runtime_owner = owner;
                      juno_runtime_depth++;
                      portEXIT_CRITICAL(&juno_runtime_mux);
                      return;
                    }
                    if (++tries >= JUNO_RUNTIME_PATIENCE && juno_runtime_reserved == 0u) juno_runtime_reserved = owner;
                    portEXIT_CRITICAL(&juno_runtime_mux);
                    juno_gc_lock_wait();
                    if (!waiting) {
                      waiting = true;
                      waitStart = xTaskGetTickCount();
                    }
                    if (xTaskGetTickCount() - waitStart > 1u) {
                      vTaskDelay(1);
                    } else {
                      taskYIELD();
                    }
                  }
                }

                extern "C" void juno_runtime_exit() {
                  portENTER_CRITICAL(&juno_runtime_mux);
                  if (juno_runtime_owner == juno_runtime_self() && juno_runtime_depth != 0u) {
                    if (--juno_runtime_depth == 0u) juno_runtime_owner = 0u;
                  }
                  portEXIT_CRITICAL(&juno_runtime_mux);
                }
                """;
    }

    @Override
    public String memoryBarrierInstruction() {
        return riscv() ? "fence rw, rw" : "memw";
    }

    @Override
    public String wideAccessHelpers() {
        return """
                extern "C" uint64_t juno_wide_load(const uint32_t* address) {
                  juno_runtime_enter();
                  uint64_t value = static_cast<uint64_t>(address[0]) | (static_cast<uint64_t>(address[1]) << 32);
                  juno_runtime_exit();
                  return value;
                }

                extern "C" void juno_wide_store(uint32_t* address, uint32_t low, uint32_t high) {
                  juno_runtime_enter();
                  address[0] = low;
                  address[1] = high;
                  juno_runtime_exit();
                }
                """;
    }

    @Override
    public String delayMillisFunction() {
        return "delay";
    }

    @Override
    public String rebootStatement() {
        return "ESP.restart();";
    }

    @Override
    public String delayMicrosFunction() {
        return "delayMicroseconds";
    }

    @Override
    public String gpioFunction(String arduinoFunction) {
        return PIN_REMAP_WRAPPERS.getOrDefault(arduinoFunction, arduinoFunction);
    }

    /** The Nano's printed pin number, translated as the other GPIO wrappers in the core glue translate it. */
    @Override
    public String pulseInPin() {
        return "juno_nano_pin(pin)";
    }

    /**
     * The ESP32 family's two spare UARTs; {@code Serial} is the console. Their pins are routed through the GPIO
     * matrix, so {@code NativeUart.of(port, rx, tx)} can open them on any pins, such as a Cardputer Cap's GPS.
     */
    @Override
    public List<String> uartPorts() {
        return List.of("", "Serial1", "Serial2");
    }

    @Override
    public String uartBeginOnPins() {
        return "port.begin(static_cast<unsigned long>(baud), SERIAL_8N1, rx, tx);";
    }

    /**
     * The Cardputer's Grove port (SDA GPIO2, SCL GPIO1), the ESP32-CAM's SCCB pins (SDA GPIO26, SCL GPIO27) and the
     * CoreP4X's PORT.A (SDA GPIO18, SCL GPIO16).
     */
    @Override
    public String i2cPinSetup() {
        return switch (core) {
            case M5STACK_ESP32 -> "Wire.setPins(2, 1);\n  ";
            case M5STACK_CHAIN_CAPTAIN -> "Wire.setPins(3, 2);\n  ";
            case ESP32_CAM -> "Wire.setPins(26, 27);\n  ";
            case M5STACK_ESP32_P4 -> "Wire.setPins(18, 16);\n  ";
            default -> "";
        };
    }

    /** The CoreP4X's {@code A0}-{@code A5} are GPIO16-GPIO21; the other boards keep the classic numbers. */
    @Override
    public String gpioAnalogPins() {
        return core == ArduinoCore.M5STACK_ESP32_P4 ? "16, 17, 18, 19, 20, 21" : CoreRuntime.super.gpioAnalogPins();
    }

    @Override
    public String gpioAdditionalDigitalPins() {
        return core == ArduinoCore.M5STACK_ESP32 || core == ArduinoCore.M5STACK_CHAIN_CAPTAIN
                ? "1, 2, 10, 12, 14, 38, 39, 40, 41, 42, 43, 44, 46, -1"
                : "-1";
    }

    @Override
    public String gpioAdditionalAnalogPins() {
        return core == ArduinoCore.M5STACK_ESP32 || core == ArduinoCore.M5STACK_CHAIN_CAPTAIN
                ? "1, 2, 10, -1" : "-1";
    }

    @Override
    public boolean usesM5Unified() {
        return core == ArduinoCore.M5STACK_CHAIN_CAPTAIN || core == ArduinoCore.M5STACK_ESP32_P4;
    }

    /** The CoreP4X powers its SD socket through an I/O expander that M5Unified switches on. */
    @Override
    public boolean sdCardNeedsM5Device() {
        return core == ArduinoCore.M5STACK_ESP32_P4;
    }

    /**
     * {@code LED_BUILTIN} under the core's default "By Arduino pin" numbering. The CoreP4X has no LED on a GPIO, so a
     * program that asks for it is rejected rather than handed a pin wired to something else.
     */
    @Override
    public int builtinLedPin() {
        if (core == ArduinoCore.M5STACK_ESP32_P4) {
            throw new CompileException("M5Stack CoreP4X has no built-in LED; use an LED on a pin of your own");
        }
        return core == ArduinoCore.ESP32_CAM ? 33 : 13;
    }

    @Override
    public String ledMatrixType() {
        throw unsupported("an LED matrix");
    }

    @Override
    public int ledMatrixColumns() {
        throw unsupported("an LED matrix");
    }

    /** {@code WiFi.h} covers the station calls; {@code WiFiUdp.h} adds the UDP socket {@code Udp} and SNTP use. */
    @Override
    public String wifiIncludes(boolean udp) {
        return udp ? "#include <WiFi.h>\n#include <WiFiUdp.h>\n" : "#include <WiFi.h>\n";
    }

    private boolean radioIsAddOn() {
        return core == ArduinoCore.M5STACK_ESP32_P4;
    }

    /** Starts the CoreP4X's add-on, for Wi-Fi and Bluetooth LE alike. */
    @Override
    public String radioAddOnHelpers() {
        return radioIsAddOn() ? runtimeSource.load("esp32/stamp-add-on-c6.cpp") : "";
    }

    /**
     * Station and access-point helpers over the core's {@code WiFi} class ({@code softAP} for the access point). The
     * CoreP4X's radio is an add-on, so there each call that needs it first checks that the add-on answers; 255 is
     * {@code Wifi.STATUS_NO_SHIELD}.
     */
    @Override
    public String wifiHelpers() {
        boolean addOn = radioIsAddOn();
        return runtimeSource.load("esp32/wifi.cpp")
                .replace("${JUNO_WIFI_SCAN_GUARD}", addOn ? "\n  if (!juno_add_on_begin()) return -1;" : "")
                .replace("${JUNO_WIFI_BEGIN_GUARD}", addOn ? "\n  if (!juno_add_on_begin()) return;" : "")
                .replace("${JUNO_WIFI_STATUS_GUARD}", addOn ? "\n  if (!juno_add_on_running) return 255;" : "");
    }

    /** A {@code WiFiServer} on the station interface; the shared request parser reads its accepted clients. */
    @Override
    public String httpServerTransport() {
        return runtimeSource.load("esp32/http-server-transport.cpp");
    }

    /**
     * The same {@code WiFiServer}, each accepted client wrapped in an mbedTLS server session; both of the core's
     * mbedTLS generations (2.x in {@code arduino:esp32} 2.0, 3.x in the 3.x cores such as the Cardputer's) are handled.
     */
    @Override
    public String httpsServerTransport() {
        return runtimeSource.load("esp32/https-server-transport.cpp");
    }

    @Override
    public String udpDeclaration() {
        return "static WiFiUDP juno_udp;";
    }

    @Override
    public String tcpClientHelpers() {
        return "using JunoTcpClient = WiFiClient;\n";
    }

    /**
     * The TLS client's includes. mbedTLS 3 (the Espressif 3.x cores, such as the LILYGO T-Display-S3's) dropped
     * {@code mbedtls_sha256_ret}, which mbedTLS 2 (Arduino's 2.x core on the Nano ESP32) still needs, so the SPKI pin
     * check hashes through {@code JUNO_SHA256}, chosen by the version the core ships.
     */
    @Override
    public String httpsInclude() {
        return """
                #include <WiFiClientSecure.h>
                #include "mbedtls/version.h"
                #include "mbedtls/x509_crt.h"
                #include "mbedtls/pk.h"
                #include "mbedtls/sha256.h"
                #if MBEDTLS_VERSION_MAJOR >= 3
                #define JUNO_SHA256(input, length, output) mbedtls_sha256(input, length, output, 0)
                #else
                #define JUNO_SHA256(input, length, output) mbedtls_sha256_ret(input, length, output, 0)
                #endif
                """;
    }

    /**
     * The TLS client checks the server's chain against Mozilla's trusted roots, bundled as the core's
     * {@code setCACertBundle} format from {@code esp32/ca-certificates.pem} (curl's extract of Mozilla's list, MPL 2.0).
     * The core's TLS library checks validity dates against {@code time()}, which the board leaves near 1970, so every
     * connection first sets the system clock over SNTP. Without a clock the connection fails closed.
     */
    @Override
    public String httpsHelpers() {
        return httpsHelpers(HttpsTrust.BOARD);
    }

    @Override
    public String httpsHelpers(HttpsTrust trust) {
        if (!trust.usesBoardRoots()) {
            return """
                    struct JunoEspTlsClient : WiFiClientSecure {
                      JunoEspTlsClient() {
                        if (juno_runtime_trusted_ca != nullptr) {
                          setCACert(juno_runtime_trusted_ca);
                        }
                      }
                      using WiFiClientSecure::connect;
                      int connect(const char* host, uint16_t port) override {
                        if (!juno_esp_tls_clock()) {
                          juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TIME);
                          return 0;
                        }
                        int result = WiFiClientSecure::connect(host, port);
                        if (result != 0 && juno_tls_spki_pinning_configured()) {
                          const mbedtls_x509_crt* peer = getPeerCertificate();
                          uint8_t der[1024];
                          int written = peer == nullptr ? 0 : mbedtls_pk_write_pubkey_der(
                              const_cast<mbedtls_pk_context*>(&peer->pk), der, sizeof(der));
                          uint8_t digest[32];
                          if (written <= 0 || JUNO_SHA256(der + sizeof(der) - written, written, digest) != 0
                              || !juno_tls_spki_matches(digest)) {
                            juno_tls_set_error(JUNO_TLS_ERROR_PIN_MISMATCH);
                            stop();
                            return 0;
                          }
                        }
                        juno_tls_set_error(result == 0 ? JUNO_TLS_ERROR_HANDSHAKE : JUNO_TLS_OK);
                        return result;
                      }
                    };
                    """;
        }
        String customCa = System.getenv("JUNO_TLS_CA");
        String defaultTrust;
        String defaultTrustConfiguration;
        if (customCa != null && !customCa.isBlank()) {
            defaultTrust = CertificateBundle.cPem("juno_custom_ca", customCa);
            defaultTrustConfiguration = "setCACert(juno_custom_ca);";
        } else {
            defaultTrust = CertificateBundle.fromPem(runtimeSource.load("esp32/ca-certificates.pem"))
                    .cArray("juno_ca_bundle");
            // Arduino's arduino-esp32 2.x core (the Nano ESP32) takes the bundle alone; the ESP-IDF 5 cores behind the
            // M5Stack and the ESP32-CAM also take its size.
            defaultTrustConfiguration = this.core == ArduinoCore.ESP32
                    ? "setCACertBundle(juno_ca_bundle);"
                    : "setCACertBundle(juno_ca_bundle, sizeof(juno_ca_bundle));";
        }
        // The client also checks the program's own certificate, which httpsTrustHelpers declares and sets; without one it
        // stays null and the board's roots are used.
        String programTrust = trust.usesProgramTrust() ? "" : "static const char* juno_runtime_trusted_ca = nullptr;\n";
        return defaultTrust + programTrust + """
                struct JunoEspTlsClient : WiFiClientSecure {
                  JunoEspTlsClient() {
                    if (juno_runtime_trusted_ca != nullptr) {
                      setCACert(juno_runtime_trusted_ca);
                    } else {
                      ${JUNO_DEFAULT_TRUST}
                    }
                  }
                  using WiFiClientSecure::connect;
                  int connect(const char* host, uint16_t port) override {
                    if (!juno_esp_tls_clock()) {
                      juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TIME);
                      return 0;
                    }
                    int result = WiFiClientSecure::connect(host, port);
                    if (result != 0 && juno_tls_spki_pinning_configured()) {
                      const mbedtls_x509_crt* peer = getPeerCertificate();
                      uint8_t der[1024];
                      int written = peer == nullptr ? 0 : mbedtls_pk_write_pubkey_der(
                          const_cast<mbedtls_pk_context*>(&peer->pk), der, sizeof(der));
                      uint8_t digest[32];
                      if (written <= 0 || JUNO_SHA256(der + sizeof(der) - written, written, digest) != 0
                          || !juno_tls_spki_matches(digest)) {
                        juno_tls_set_error(JUNO_TLS_ERROR_PIN_MISMATCH);
                        stop();
                        return 0;
                      }
                    }
                    juno_tls_set_error(result == 0 ? JUNO_TLS_ERROR_HANDSHAKE : JUNO_TLS_OK);
                    return result;
                  }
                };
                """.replace("${JUNO_DEFAULT_TRUST}", defaultTrustConfiguration);
    }

    /**
     * The clock the TLS client checks certificate dates against: set over SNTP when it still reads near 1970, and false
     * when no time arrives, so the connection fails instead of checking dates against a wrong clock. The HTTPS client
     * and the SMTP STARTTLS path both call it before their handshake, so it also points the TLS library's allocator at
     * {@code esp32/tls-memory.cpp}, which keeps the record buffers out of the scarce internal memory.
     */
    @Override
    public String tlsClockHelpers() {
        String signatures = core == ArduinoCore.M5STACK_ESP32_P4 ? runtimeSource.load("esp32/core-p4x-ecdsa.cpp") : "";
        return runtimeSource.load("common/tls-state.cpp") + runtimeSource.load("esp32/tls-memory.cpp") + signatures + """
                static bool juno_esp_tls_clock() {
                  juno_esp_tls_memory();
                  if (juno_tls_accept_time(time(nullptr))) return true;
                  if (time(nullptr) < JUNO_TLS_MIN_VALID_TIME) {
                    configTime(0, 0, "pool.ntp.org", "time.google.com");
                    for (int attempt = 0; attempt < 100 && !juno_tls_accept_time(time(nullptr)); attempt++) delay(100);
                  }
                  return juno_tls_accept_time(time(nullptr));
                }
                """;
    }

    @Override
    public String httpsTrustHelpers() {
        return runtimeSource.load("common/https-trust.cpp") + """
                static const char* juno_runtime_trusted_ca = nullptr;

                // A null certificate goes back to the board's own trust.
                extern "C" int32_t juno_http_set_trusted_certificate(const uint8_t* certificate, int32_t length) {
                  if (certificate == nullptr) {
                    juno_runtime_trusted_ca = nullptr;
                    return 1;
                  }
                  if (!juno_https_pem_certificate_chain(certificate, length)) {
                    juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TRUST);
                    return 0;
                  }
                  juno_runtime_trusted_ca = reinterpret_cast<const char*>(certificate);
                  juno_tls_set_error(JUNO_TLS_OK);
                  return 1;
                }
                extern "C" int32_t juno_http_set_spki_pins(const uint8_t* primary, int32_t primaryLength,
                    const uint8_t* backup, int32_t backupLength) {
                  return juno_tls_configure_spki_pins(primary, primaryLength, backup, backupLength) ? 1 : 0;
                }
                """;
    }

    @Override
    public String httpsClientDeclaration() {
        return "JunoEspTlsClient client;";
    }

    /**
     * The STARTTLS client checks the server's chain against the same Mozilla roots as {@link #httpsHelpers}. They go in
     * as one PEM string: {@code ESP_SSLClient}'s {@code setCACert} builds a trust anchor for every certificate in it.
     * Like the HTTPS client, it checks certificate dates against {@code time()}, so the clock is set over SNTP first by
     * {@code juno_esp_tls_clock}. Without a clock it fails closed with {@code -13}.
     */
    @Override
    public String smtpStarttlsTrust() {
        return CertificateBundle.cPem("juno_smtp_ca", runtimeSource.load("esp32/ca-certificates.pem")) + """
                  if (!juno_esp_tls_clock()) return JUNO_TLS_ERROR_INVALID_TIME;
                  client.setCACert(juno_smtp_ca);""";
    }

    /**
     * The ESP32's task watchdog fires from an interrupt, so the halt keeps interrupts on: the main task stays subscribed
     * and is never fed again, and the watchdog resets the board after its timeout instead of the board hanging.
     */
    @Override
    public String panicHalt() {
        return "for (;;) {}";
    }

    @Override
    public String yieldFunction() {
        return runtimeSource.load("esp32/core-glue.cpp")
                + runtimeSource.load("esp32/backedge-yield.cpp").replace("${JUNO_READ_CYCLE_COUNT}",
                        riscv() ? "__asm__ __volatile__(\"csrr %0, mcycle\" : \"=r\"(now));"
                                : "__asm__ __volatile__(\"rsr %0, ccount\" : \"=a\"(now));");
    }

    @Override
    public String watchdogYieldFunction() {
        return yieldFunction() + runtimeSource.load("esp32/watchdog-yield.cpp");
    }

    /**
     * Only the task that runs {@code main} is subscribed, but {@code yield()} and the safepoints also run on the other
     * virtual-thread carrier and on the core's Wi-Fi tasks, where {@code esp_task_wdt_reset()} logs
     * {@code task not found} on every call; the refresh therefore feeds the watchdog only from a subscribed task.
     */
    @Override
    public WatchdogRuntime watchdog(int timeoutMillis) {
        int timeoutSeconds = Math.ceilDiv(timeoutMillis, 1000);
        return new WatchdogRuntime("#include <esp_task_wdt.h>\n", taskWatchdogSetup(timeoutSeconds),
                "if (esp_task_wdt_status(nullptr) == ESP_OK) esp_task_wdt_reset();", Math.multiplyExact(timeoutSeconds, 1000));
    }

    /**
     * Arduino-ESP32 2.x takes the timeout in seconds; the ESP-IDF 5 core behind the M5Stack takes a configuration
     * structure ({@code timeout_ms}, {@code idle_core_mask}, {@code trigger_panic}) with the idle tasks unsubscribed.
     * That core starts the task watchdog itself at boot, so {@code esp_task_wdt_init} reports
     * {@code ESP_ERR_INVALID_STATE} and leaves its own timeout in place; {@code esp_task_wdt_reconfigure} applies ours.
     */
    private String taskWatchdogSetup(int timeoutSeconds) {
        return switch (core) {
            case ESP32_CAM, M5STACK_ESP32, M5STACK_ESP32_P4, ESP32_S3 -> "esp_task_wdt_config_t config = {" + timeoutSeconds * 1000 + "u, 0u, true};\n"
                    + "if (esp_task_wdt_init(&config) == ESP_ERR_INVALID_STATE) esp_task_wdt_reconfigure(&config);\n"
                    + "esp_task_wdt_add(nullptr);";
            default -> "esp_task_wdt_init(" + timeoutSeconds + "u, true);\nesp_task_wdt_add(nullptr);";
        };
    }

    /** The T-Display-S3's ST7789 panel, driven through M5GFX's LovyanGFX classes on the S3's 8-bit i80 bus. */
    @Override
    public Optional<String> displayPanelIncludes() {
        return core == ArduinoCore.ESP32_S3 ? Optional.of("#include <M5GFX.h>\n#include <lgfx/v1/panel/Panel_ST7789.hpp>\n") : Optional.empty();
    }

    @Override
    public Optional<String> displayPanelHelpers() {
        return core == ArduinoCore.ESP32_S3
                ? Optional.of(runtimeSource.load("esp32/t-display-s3-panel.cpp"))
                : Optional.empty();
    }

    @Override
    public String parallelBusHelpers() {
        throw unsupported("ParallelBus");
    }

    @Override
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        if (core == ArduinoCore.ESP32_CAM) {
            return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes,
                    "static SPIClass juno_sd_spi(VSPI);",
                    "juno_sd_spi.begin(14, 2, 15, chipSelectPin), juno_sd.begin(SdSpiConfig(chipSelectPin, SHARED_SPI, "
                            + "SD_SCK_MHZ(20), &juno_sd_spi))");
        }
        if (sdCardNeedsM5Device()) {
            return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes,
                    runtimeSource.load("esp32/core-p4x-sd-spi.cpp"), "juno_core_p4x_sd_begin(juno_sd, chipSelectPin)");
        }
        return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes,
                "", "juno_sd.begin(juno_nano_pin(chipSelectPin))");
    }

    @Override
    public String flashHelpers() {
        throw unsupported("flash usage queries");
    }

    @Override
    public String uuidRandomHelpers() {
        return runtimeSource.load("esp32/uuid-random.cpp");
    }

    /** The AI Thinker ESP32-CAM's OV2640 driver, shipped with the core as {@code esp_camera}. */
    @Override
    public String cameraIncludes() {
        requireCamera();
        return """
                #include <esp_camera.h>
                #include <string.h>
                """;
    }

    /** JPEG frames from the OV2640 into PSRAM, copied into the program's buffer by {@code juno_camera_capture}. */
    @Override
    public String cameraHelpers() {
        requireCamera();
        return runtimeSource.load("esp32/camera.cpp");
    }

    /** The ESP32 capability allocator-backed generic PSRAM service. */
    @Override
    public String psramHelpers() {
        return runtimeSource.load("esp32/psram.cpp");
    }

    /** The JLM1 engine's int8 row kernels over PSRAM buffers; the engine itself is Java. */
    @Override
    public String languageModelHelpers() {
        return runtimeSource.load("esp32/language-model.cpp");
    }

    private void requireCamera() {
        if (core != ArduinoCore.ESP32_CAM) {
            throw new IllegalStateException("Only the AI Thinker ESP32-CAM has a camera on the ESP32 core");
        }
    }

    /** The core's BLE library, which the adapter below drives through the names of {@link #bleNames()}. */
    @Override
    public String bleIncludes() {
        return """
                #include <BLEAdvertisedDevice.h>
                #include <BLEClient.h>
                #include <BLEDevice.h>
                #include <BLERemoteCharacteristic.h>
                #include <BLERemoteService.h>
                #include <BLEScan.h>
                """;
    }

    @Override
    public String bleHelpers() {
        return runtimeSource.load("esp32/ble.cpp").replace("${JUNO_BLE_BEGIN_GUARD}",
                radioIsAddOn() ? "\n    if (!juno_add_on_begin()) return false;" : "");
    }

    @Override
    public BleNames bleNames() {
        return new BleNames("JunoBLEDevice", "JunoBLECharacteristic", "juno_ble");
    }

    @Override
    public String bleAdvertiserHelpers() {
        return runtimeSource.load("esp32/ble-advertiser.cpp");
    }

    /**
     * The core's BLE server and HID device. Not its {@code HIDKeyboardTypes.h}: the adapter carries its own US layout,
     * since that header's enumerators clash with M5Cardputer's keyboard macros.
     */
    @Override
    public String bleKeyboardIncludes() {
        return """
                #include <BLEDevice.h>
                #include <BLEHIDDevice.h>
                #include <BLEServer.h>
                #include <BLESecurity.h>
                """;
    }

    @Override
    public String bleKeyboardHelpers() {
        return runtimeSource.load("esp32/ble-keyboard.cpp");
    }

    @Override
    public String bleHidHostIncludes() {
        return """
                #include <BLEAdvertisedDevice.h>
                #include <BLEClient.h>
                #include <BLEDevice.h>
                #include <BLERemoteCharacteristic.h>
                #include <BLERemoteDescriptor.h>
                #include <BLERemoteService.h>
                #include <BLEScan.h>
                #include <BLESecurity.h>
                """;
    }

    /** Tried only through the CoreP4X's add-on, so the linker lets no other ESP32 board use it yet. */
    @Override
    public String bleHidHostHelpers() {
        return runtimeSource.load("esp32/ble-hid-host.cpp");
    }

    /** The core's {@code Update} library, ESP-IDF's OTA calls, and mbedTLS for the image's SHA-256. */
    @Override
    public String otaIncludes() {
        return """
                #include <Update.h>
                #include "esp_ota_ops.h"
                #include "mbedtls/version.h"
                #include "mbedtls/sha256.h"
                """;
    }

    @Override
    public String otaHelpers() {
        return runtimeSource.load("esp32/ota.cpp");
    }

    /** The core's TinyUSB HID mouse, which the adapter below names {@code Mouse}. */
    @Override
    public String mouseIncludes() {
        return "#include <USB.h>\n#include <USBHIDMouse.h>\n";
    }

    @Override
    public String mouseHelpers() {
        return runtimeSource.load("esp32/mouse.cpp");
    }

    @Override
    public String threadIncludes() {
        // The slice clock reads the core's cycle counter; on Xtensa a dual-carrier collection also spills windows.
        return """
                #include <freertos/FreeRTOS.h>
                #include <freertos/semphr.h>
                #include <freertos/task.h>
                #include <${JUNO_CYCLE_COUNT_HEADER}>
                """.replace("${JUNO_CYCLE_COUNT_HEADER}", cycleCountHeader());
    }

    /**
     * Both cores run Java at once and every Juno thread is a FreeRTOS task with its own stack, so a TLS handshake on
     * one carrier gives the runtime lock up and the other carrier, typically the program's frame loop, keeps drawing.
     */
    @Override
    public boolean releasesLockDuringNativeCalls() {
        return true;
    }

    /** FreeRTOS tasks carry the stacks; the backend preempts at safepoints rather than from a tick. */
    @Override
    public String threadPort(ResolvedRuntimeConfig config) {
        return withCycleCounter(threadRuntime.esp32Port(config.threadStackBytes()));
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config, int carrierCount) {
        return withCycleCounter(threadRuntime.esp32Port(config.threadStackBytes(), carrierCount));
    }

    /** The header declaring the call {@link #withCycleCounter} puts in the thread port. */
    private String cycleCountHeader() {
        return riscv() ? "esp_cpu.h" : "xtensa/hal.h";
    }

    /** Fills in how a thread port reads the core's cycle counter, its slice clock. */
    private String withCycleCounter(String port) {
        return port.replace("${JUNO_CYCLE_COUNT_HEADER}", cycleCountHeader())
                .replace("${JUNO_CYCLE_COUNT}", riscv() ? "esp_cpu_get_cycle_count()" : "xthal_get_ccount()");
    }

    @Override
    public boolean hasNvs() {
        return true;
    }

    @Override
    public String nvsHelpers() {
        return runtimeSource.load("common/nvs.cpp");
    }

    @Override
    public boolean preemptsAsynchronously() {
        return false;
    }

    /**
     * Four requests in flight at once: each owns its own client and lwIP socket, and the ESP32 core's stack has sockets
     * and heap to spare for them; a fifth waits for a lease.
     */
    @Override
    public int maxConcurrentHttpRequests() {
        return 4;
    }

    /** The port answers whether a slice is over, per carrier and without the runtime lock. */
    @Override
    public boolean asksPortForSlices() {
        return true;
    }

    private CompileException unsupported(String feature) {
        return core.architecture().unsupported(feature + " on the ESP32 core");
    }
}
