package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.runtime.RuntimeSource;
import io.github.jabrena.juno.backend.runtime.ShimLibraries;
import io.github.jabrena.juno.backend.runtime.SntpServer;
import io.github.jabrena.juno.backend.runtime.ThreadRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.backend.runtime.spi.WatchdogRuntime;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.board.ArduinoCore;

/**
 * The Raspberry Pi Pico 2 W's {@code rp2040:rp2040} core (Earle Philhower's arduino-pico) on its RP2350 Cortex-M33:
 * {@code delay()}/{@code delayMicroseconds()} are real {@code extern "C"} symbols the assembly calls directly, and the
 * core's own weak {@code yield()} serves the generated loop backedges. GPIO, delays, serial and the CYW43439's Wi-Fi
 * (through the core's {@code WiFi} library, whose {@code WiFiClass} mirrors WiFiS3's station and access-point calls)
 * are wired; optional facilities reuse the core's BearSSL, watchdog, BLE, USB HID and the shared Thumb-2 thread port.
 *
 * @since 0.1.0
 */
final class Rp2350CoreRuntime implements CoreRuntime {
    private final RuntimeSource runtimeSource = new RuntimeSource();
    private final ShimLibraries shimLibraries = new ShimLibraries();
    private final ThreadRuntime threadRuntime = new ThreadRuntime();

    @Override
    public int carrierCount() {
        return ArduinoCore.RP2350.carrierCount();
    }

    /** Two carriers run on arduino-pico's FreeRTOS SMP, a board menu option. */
    @Override
    public String fqbnOptions(int carrierCount) {
        return carrierCount > 1 ? ",os=freertos" : "";
    }

    /** arduino-pico's FreeRTOS CORE0 task has a 4 KiB stack, too small for main: main gets a task of its own. */
    @Override
    public String mainLauncher(int carrierCount) {
        return carrierCount > 1 ? "juno_launch_main" : "";
    }

    @Override
    public String runtimeLock() {
        return """
                // Recursive lock shared by both Cortex-M33 carriers.
                static volatile uint32_t juno_runtime_owner = 0u;
                static volatile uint32_t juno_runtime_depth = 0u;

                extern "C" bool juno_runtime_owned() {
                  return juno_runtime_owner == get_core_num() + 1u;
                }

                extern "C" void juno_runtime_enter() {
                  uint32_t owner = get_core_num() + 1u;
                  for (;;) {
                    if (juno_runtime_owner == owner) {
                      juno_runtime_depth++;
                      return;
                    }
                    uint32_t expected = 0u;
                    if (__atomic_compare_exchange_n(&juno_runtime_owner, &expected, owner, false, __ATOMIC_ACQUIRE,
                                                    __ATOMIC_RELAXED)) {
                      juno_runtime_depth = 1u;
                      return;
                    }
                    juno_gc_lock_wait();
                    yield();
                  }
                }

                extern "C" void juno_runtime_exit() {
                  if (juno_runtime_owner == get_core_num() + 1u && juno_runtime_depth != 0u
                      && --juno_runtime_depth == 0u) {
                    __atomic_store_n(&juno_runtime_owner, 0u, __ATOMIC_RELEASE);
                  }
                }
                """;
    }

    @Override
    public String memoryBarrierInstruction() {
        return "dmb ish";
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
        return "rp2040.reboot();";
    }

    @Override
    public String delayMicrosFunction() {
        return "delayMicroseconds";
    }

    /**
     * {@code PIN_LED} of the core's {@code rpipico2w} variant: the LED hangs off the CYW43439's {@code WL_GPIO0}, not an
     * RP2350 GPIO, and the core's CYW43 layer overrides the weak {@code pinMode}/{@code digitalWrite} to route pins 64
     * and above to the radio chip.
     */
    @Override
    public int builtinLedPin() {
        return 64;
    }

    /** {@code A0..A2} are the Pico's three header ADC inputs, GP26..GP28; it has no {@code A3..A5}. */
    @Override
    public String gpioAnalogPins() {
        return "26, 27, 28, -1, -1, -1";
    }

    /**
     * The {@code GPn}/{@code GPIOn} names of the header pins. GP23..GP25 and GP29 are not broken out on the Pico 2 W:
     * the CYW43439 radio uses them.
     */
    @Override
    public String gpioAdditionalDigitalPins() {
        return "0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 26, 27, 28, -1";
    }

    @Override
    public String gpioAdditionalAnalogPins() {
        return "26, 27, 28, -1";
    }

    /**
     * The core's {@code Wire} defaults to GP4/GP5, which no Grove socket reaches; Juno's I2C bus is I2C0 on GP8 (SDA)
     * and GP9 (SCL) instead, the pins of the Grove Shield for Pi Pico's I2C0 socket.
     */
    @Override
    public String i2cPinSetup() {
        return "Wire.setSDA(8);\n  Wire.setSCL(9);\n  ";
    }

    @Override
    public String ledMatrixType() {
        throw unsupported("an LED matrix");
    }

    @Override
    public int ledMatrixColumns() {
        throw unsupported("an LED matrix");
    }

    /** The core's {@code WiFi.h} also declares {@code WiFiClient}, {@code WiFiServer} and {@code WiFiUDP}. */
    @Override
    public String wifiIncludes(boolean udp) {
        return "#include <WiFi.h>\n";
    }

    /** The shared station and access-point helpers: the core's {@code WiFi} has WiFiS3's {@code begin}/{@code beginAP}. */
    @Override
    public String wifiHelpers() {
        // arduino-pico runs the access point beside the station; disconnectAP() stops only the access point. While only the
        // access point is up, its begin() would open another one under the network's name, unless it is told to do both.
        // It also refuses to open one that is still up, so a reopened setup network starts again from nothing.
        return shimLibraries.wifiHelpers(new ShimLibraries.AccessPointCalls(
                "WiFi.disconnectAP();\n  if (WiFi.status() != WL_CONNECTED) WiFi.disconnect();",
                "if (WiFi.getMode() == WIFI_AP) WiFi.mode(WIFI_AP_STA);",
                "WiFi.disconnectAP();"));
    }

    @Override
    public String httpServerTransport() {
        return runtimeSource.load("renesas/http-server-transport.cpp");
    }

    @Override
    public String httpsServerTransport() {
        return runtimeSource.load("rp2350/https-server-transport.cpp");
    }

    @Override
    public String trustZoneHelpers() {
        return runtimeSource.load("rp2350/trustzone.cpp");
    }

    @Override
    public String udpDeclaration() {
        return "static WiFiUDP juno_udp;";
    }

    @Override
    public String tcpClientHelpers() {
        return "using JunoTcpClient = WiFiClient;\n";
    }

    @Override
    public String httpsInclude() {
        return "#include <WiFiClientSecure.h>\n";
    }

    @Override
    public String httpsHelpers() {
        return httpsHelpers(HttpsTrust.BOARD);
    }

    /**
     * Four requests in flight, as on the ESP32 and Portenta cores: each owns its own client and lwIP socket on the core's
     * CYW43 stack, and four TLS sessions fit its heap. On a Pico 2 W, four parallel 1 s HTTP requests take 1.6 s instead
     * of 2.7 s with two leases; HTTPS is unchanged, since its handshakes are CPU-bound. A fifth waits for a lease.
     */
    @Override
    public int maxConcurrentHttpRequests() {
        return 4;
    }

    @Override
    public String httpsClientDeclaration() {
        return "JunoPicoTlsClient client;";
    }

    @Override
    public String httpsHelpers(HttpsTrust trust) {
        String roots = trust.usesBoardRoots()
                ? CertificateBundle.cPem("juno_pico_ca", runtimeSource.load("esp32/ca-certificates.pem"))
                : "";
        // BearSSL takes parsed trust anchors, not PEM text: the bundle is parsed once, on the first HTTPS client.
        String defaultTrust = !trust.usesBoardRoots() ? "" : """
                static BearSSL::X509List* juno_pico_anchors = nullptr;
                      if (juno_pico_anchors == nullptr) juno_pico_anchors = new BearSSL::X509List(juno_pico_ca);
                      setTrustAnchors(juno_pico_anchors);""";
        String programTrust = trust.usesProgramTrust() ? "" : "static const char* juno_runtime_trusted_ca = nullptr;\n";
        return roots + programTrust + """
                struct JunoPicoTlsClient : BearSSL::WiFiClientSecure {
                  JunoPicoTlsClient() {
                    if (juno_runtime_trusted_ca != nullptr) {
                      setTrustAnchors(new BearSSL::X509List(juno_runtime_trusted_ca));
                    } else {
                      ${JUNO_DEFAULT_TRUST}
                    }
                  }

                  int connect(const char* host, uint16_t port) override {
                    if (!juno_pico_tls_clock()) {
                      juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TIME);
                      return 0;
                    }
                    int result = BearSSL::WiFiClientSecure::connect(host, port);
                    juno_tls_set_error(result == 0 ? JUNO_TLS_ERROR_HANDSHAKE : JUNO_TLS_OK);
                    return result;
                  }
                };
                """.replace("${JUNO_DEFAULT_TRUST}", defaultTrust);
    }

    @Override
    public String tlsClockHelpers() {
        return runtimeSource.load("common/tls-state.cpp") + """
                // BearSSL checks certificate validity dates against the board's clock, which starts in 1970. Do not
                // proceed when NTP cannot establish a trustworthy time reference.
                static bool juno_pico_tls_clock() {
                  if (juno_tls_accept_time(time(nullptr))) return true;
                  NTP.begin(${JUNO_SNTP_HOST});
                  NTP.waitSet(10000);
                  return juno_tls_accept_time(time(nullptr));
                }
                """.replace("${JUNO_SNTP_HOST}", SntpServer.from(System.getenv()).cppHost());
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
                extern "C" int32_t juno_http_set_spki_pins(const uint8_t*, int32_t, const uint8_t*, int32_t) {
                  return 0;
                }
                """;
    }

    @Override
    public String smtpStarttlsTrust() {
        return CertificateBundle.cPem("juno_pico_smtp_ca", runtimeSource.load("esp32/ca-certificates.pem")) + """
                  if (!juno_pico_tls_clock()) return JUNO_TLS_ERROR_INVALID_TIME;
                  client.setCACert(juno_pico_smtp_ca);
                """;
    }

    /** The core already defines a weak {@code yield()}; the shim leaves it in place. */
    @Override
    public String yieldFunction() {
        return "// The arduino-pico core provides yield(); the generated assembly's `bl yield` reaches it directly.\n";
    }

    @Override
    public WatchdogRuntime watchdog(int timeoutMillis) {
        return new WatchdogRuntime("#include <hardware/watchdog.h>\n", "watchdog_enable(" + timeoutMillis + "u, true);",
                "watchdog_update();", timeoutMillis);
    }

    @Override
    public String parallelBusHelpers() {
        throw unsupported("ParallelBus");
    }

    /** SdFat on the core's default hardware SPI bus. */
    @Override
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes);
    }

    @Override
    public String flashHelpers() {
        throw unsupported("BoardMemory flash figures");
    }

    @Override
    public String uuidRandomHelpers() {
        return runtimeSource.load("rp2350/uuid-random.cpp");
    }

    @Override
    public String threadIncludes() {
        return "";
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config) {
        return threadRuntime.rp2350Port(
                config.threadStackBytes(), 1);
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config, int carrierCount) {
        return threadRuntime.rp2350Port(
                config.threadStackBytes(), carrierCount);
    }

    @Override
    public String bleIncludes() {
        return "#include <BLE.h>\n";
    }

    @Override
    public String bleHelpers() {
        return runtimeSource.load("rp2350/ble.cpp");
    }

    @Override
    public BleNames bleNames() {
        return new BleNames("JunoPicoBleDevice", "JunoPicoBleCharacteristic", "juno_pico_ble");
    }

    @Override
    public String mouseIncludes() {
        return "#include <Mouse.h>\n";
    }

    private CompileException unsupported(String feature) {
        return Architecture.THUMB2.unsupported(feature + " on the Raspberry Pi Pico 2 W");
    }
}
