package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.runtime.RuntimeSource;
import io.github.jabrena.juno.backend.runtime.ShimLibraries;
import io.github.jabrena.juno.backend.runtime.SntpServer;
import io.github.jabrena.juno.backend.runtime.ThreadRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoprocessorImage;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.backend.runtime.spi.WatchdogRuntime;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.board.ArduinoCore;

import java.util.List;
import java.util.Optional;

/**
 * The Arduino Portenta H7 M7 variant of the Arduino Mbed core. Its standard Arduino delay and GPIO functions are real
 * symbols, so the Thumb-2 backend can use direct calls. The Portenta's built-in RGB LED is exposed by the variant as
 * digital pin 24 ({@code LED_BUILTIN}).
 *
 * <p>The basic Arduino runtime pieces shared with the UNO R4 are inherited. Thread execution uses Mbed OS's RTOS
 * threads rather than the UNO R4's bare-metal stack switcher.
 *
 * @since 0.1.0
 */
@SuppressWarnings("PMD.CyclomaticComplexity")
final class MbedPortentaCoreRuntime extends RenesasCoreRuntime implements CoreRuntime {
    private final RuntimeSource runtimeSource = new RuntimeSource();
    private final ShimLibraries shimLibraries = new ShimLibraries();
    private final ThreadRuntime threadRuntime = new ThreadRuntime();
    private final PortentaTrustedRoots trustedRoots = new PortentaTrustedRoots(runtimeSource);

    @Override
    public String wifiIncludes(boolean udp) {
        return "#include <WiFi.h>\n";
    }

    @Override
    public String wifiHelpers() {
        // The Mbed Portenta WiFi library requires the password argument even for an open AP.
        // Its WiFi.begin() leaves the access point up and keeps routing the network calls through it, so the access point
        // ends before a join: disconnect() stops it, then end() forgets it, which hands the calls to the station.
        return shimLibraries.wifiHelpers(new ShimLibraries.AccessPointCalls("", "juno_wifi_end_ap();",
                        """
                        if (WiFi.status() == WL_AP_LISTENING || WiFi.status() == WL_AP_CONNECTED) {
                            WiFi.disconnect();
                            WiFi.end();
                          }"""))
                .replace("WiFi.beginAP(ssid);", "WiFi.beginAP(ssid, \"\");");
    }

    @Override
    public String i2cBus() {
        // The Portenta variant exposes its secondary I2C bus as Wire1.
        return "Wire1";
    }

    /**
     * {@code Wire} is the H7's I2C0 (D11/D12, Hat Carrier header pins 27/28), {@code Wire1} its internal bus and
     * {@code Wire2} its I2C2 (PH12/PH11, header pins 3/5, the Grove Base Hat's I2C sockets).
     */
    @Override
    public List<String> i2cBuses() {
        return List.of("Wire", "Wire1", "Wire2");
    }

    /**
     * {@code Serial} is the USB console. {@code Serial1} is D13/D14 (Hat Carrier header pins 29/32), {@code Serial2}
     * PA15/PF6 and {@code Serial3} PJ8/PJ9 (header pins 8/10, the Grove Base Hat's UART socket).
     */
    @Override
    public List<String> uartPorts() {
        return List.of("", "Serial1", "Serial2", "Serial3");
    }

    /**
     * The Hat Carrier's Raspberry Pi header reaches STM32 pins that have no Arduino number, so the core's raw pin
     * indices are accepted under the names {@code GPIO159} (PI5, pin 16), {@code GPIO160} (PI6, pin 15) and
     * {@code GPIO161} (PI7, pin 18). {@code GPIO14} is the variant's D14 (PA9, {@code Serial1} TX, pin 32), past the
     * {@code D0}..{@code D13} names. Those are the variant's own indices into its pin table, which the core's
     * {@code digitalWrite} also takes.
     */
    @Override
    public String gpioAdditionalDigitalPins() {
        return "14, 159, 160, 161, -1";
    }

    /** The H7's SPI FIFO fed directly: the core's own transfer sends one byte per driver call. */
    @Override
    public String spiWriteSource() {
        return "mbed/spi-write.cpp";
    }

    @Override
    public String sdIncludes() {
        // Mbed's headers before SdFat's: SdFat defines an F(str) macro that Mbed's templates would then expand.
        return "#include <SPI.h>\n#include <SDMMCBlockDevice.h>\n#define USE_BLOCK_DEVICE_INTERFACE 1\n#include <SdFat.h>\n";
    }

    /**
     * SdFat over the core's SDMMC block device: the Hat Carrier's microSD slot is on the H7's SDMMC2 bus, not SPI, so
     * the card has no chip select and SdFat mounts its volume through {@code JunoSdmmcDevice}. The SD and
     * {@code RandomAccessFile} helpers are otherwise the shared ones.
     */
    @Override
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes,
                runtimeSource.load("mbed/sdmmc-block-device.cpp"),
                "juno_sdmmc.begin() && static_cast<FatVolume&>(juno_sd).begin(&juno_sdmmc)");
    }

    @Override
    public boolean hasSe050C2() {
        return true;
    }

    /**
     * The H7's full-speed USB controller in host mode, the Hat Carrier's USB-A socket, through Arduino's
     * {@code Arduino_USBHostMbed5} library (not bundled with the core: {@code arduino-cli lib install
     * Arduino_USBHostMbed5}). The USB-C port keeps the serial monitor.
     */
    @Override
    public String usbHostIncludes() {
        return "#include <Arduino_USBHostMbed5.h>\n#include \"USBHost/USBHost.h\"\n";
    }

    @Override
    public String usbHostHelpers() {
        return runtimeSource.load("mbed/usb-host.cpp");
    }

    /** {@code BluetoothLe.advertise} over ArduinoBLE's raw advertising data: flags, then the manufacturer data. */
    @Override
    public String bleAdvertiserHelpers() {
        return runtimeSource.load("mbed/ble-advertiser.cpp");
    }

    /**
     * The Arduino bootloader's QSPI update path (bootloader 22 or later): the image goes into {@code UPDATE.BIN} on
     * the QSPI flash's second MBR partition, hashed with Mbed TLS's SHA-256, and the RTC backup registers hand it to
     * the bootloader on the next reset.
     */
    @Override
    public String otaIncludes() {
        return """
                #include "BlockDevice.h"
                #include "MBRBlockDevice.h"
                #include "FATFileSystem.h"
                #include "mbedtls/sha256.h"
                """;
    }

    @Override
    public String otaHelpers() {
        return runtimeSource.load("mbed/ota.cpp");
    }

    /** The Portenta H7's 8 MiB external SDRAM backs the model-memory ABI used by the JLM1 engine. */
    @Override
    public String psramHelpers() {
        return runtimeSource.load("mbed/sdram.cpp");
    }

    @Override
    public String psramIncludes() {
        return "#include <SDRAM.h>\n";
    }

    @Override
    public String languageModelHelpers() {
        return runtimeSource.load("esp32/language-model.cpp");
    }

    @Override
    public String httpsServerTransport() {
        // Portenta's WiFi facade exposes only the one-argument server constructor and no setNoDelay() method. The
        // shared transport keeps those calls for ESP32, whose WiFiServer API supports them.
        return runtimeSource.load("esp32/https-server-transport.cpp")
                .replace("    socket.setNoDelay(true);\n", "")
                .replace("WiFiServer(static_cast<uint16_t>(port), maxClients)",
                        "WiFiServer(static_cast<uint16_t>(port))")
                .replace("  juno_http_server_instance->setNoDelay(true);\n", "");
    }

    /**
     * The Mbed TLS peer certificate and the TLS socket behind the Wi-Fi client, which the date check reads, and the
     * Mbed TLS client the HTTPS client builds on.
     */
    @Override
    public String httpsInclude() {
        return """
                #include "TLSSocket.h"
                #include "MbedSSLClient.h"
                #include "mbedtls/ssl.h"
                #include "mbedtls/x509_crt.h"
                #include "mbedtls/pk.h"
                #include "mbedtls/sha256.h"
                """;
    }

    /**
     * The shared TLS state (accepted-time lower bound, diagnostics, SPKI pins): emitted for every HTTPS, SMTP and POP3
     * program, ahead of {@link #httpsTrustHelpers} and {@link #httpsHelpers}, which both use it.
     */
    @Override
    public String tlsClockHelpers() {
        return runtimeSource.load("common/tls-state.cpp");
    }

    /**
     * The Portenta Mbed Wi-Fi library otherwise looks for its CA file on the module's {@code /wlan} filesystem.
     * That filesystem is not present on every board, so keep the same Mozilla root set used by the Nano ESP32 in the
     * generated image, as DER in flash (see {@link PortentaTrustedRoots#definition}). Every TLS socket shares one chain built
     * from it, in place of the Arduino client's {@code setCACert}, which parses the whole PEM bundle again, into heap
     * copies, for each socket: that cost ~200 KB per connection and left room for a single session.
     *
     * <p>The Portenta core ships Mbed TLS prebuilt without certificate dates, so the handshake accepts an expired
     * certificate. Each connection therefore first sets the clock over SNTP ({@code JUNO_SNTP_HOST}, default
     * {@code pool.ntp.org}), then checks the validity dates of every certificate the server sent, and fails if one
     * is outside them. If no time can be set, the connection fails.
     */
    @Override
    public String httpsHelpers() {
        SntpServer server = SntpServer.from(System.getenv());
        return trustedRoots.definition() + """
                // Sets the system clock over SNTP unless it is already set; false when it cannot be set.
                static bool juno_portenta_tls_clock_once() {
                  WiFiUDP juno_tls_clock_udp;
                  if (juno_tls_clock_udp.begin(2391) == 0) return false;
                  uint8_t packet[48];
                  memset(packet, 0, sizeof(packet));
                  packet[0] = 0x1B;  // leap indicator 0, version 3, mode 3 (client)
                  uint32_t seconds = 0;
                  if (juno_tls_clock_udp.beginPacket("${HOST}", static_cast<uint16_t>(${PORT})) == 1
                      && juno_tls_clock_udp.write(packet, sizeof(packet)) == sizeof(packet)
                      && juno_tls_clock_udp.endPacket() > 0) {
                    uint32_t start = static_cast<uint32_t>(millis());
                    while (static_cast<uint32_t>(millis()) - start < 2000u) {
                      if (juno_tls_clock_udp.parsePacket() >= static_cast<int>(sizeof(packet))) {
                        juno_tls_clock_udp.read(packet, sizeof(packet));
                        if ((packet[0] & 0x07) == 4 && packet[1] != 0) {
                          seconds = (static_cast<uint32_t>(packet[40]) << 24) | (static_cast<uint32_t>(packet[41]) << 16)
                              | (static_cast<uint32_t>(packet[42]) << 8) | static_cast<uint32_t>(packet[43]);
                        }
                        break;
                      }
                      delay(10);
                    }
                  }
                  juno_tls_clock_udp.stop();
                  if (seconds <= 2208988800ul) return false;
                  set_time(static_cast<time_t>(seconds - 2208988800ul));
                  return juno_tls_accept_time(time(nullptr));
                }

                // The first UDP exchange after Wi-Fi joins can be lost, so the time is asked for up to three times.
                static bool juno_portenta_tls_clock() {
                  for (int attempt = 0; attempt < 3; attempt++) {
                    if (juno_tls_accept_time(time(nullptr))) return true;
                    if (juno_portenta_tls_clock_once()) return true;
                    delay(500);
                  }
                  return juno_tls_accept_time(time(nullptr));
                }

                // A date as one number that orders like the date itself.
                static uint64_t juno_time_key(int year, int month, int day, int hour, int minute, int second) {
                  return static_cast<uint64_t>(year) * 10000000000ull + static_cast<uint64_t>(month) * 100000000ull
                      + static_cast<uint64_t>(day) * 1000000ull + static_cast<uint64_t>(hour) * 10000ull
                      + static_cast<uint64_t>(minute) * 100ull + static_cast<uint64_t>(second);
                }

                // The Mbed TLS client behind each HTTPS client. Before every handshake it gives the socket the host name
                // (SNI) and the shared roots, in place of MbedSSLClient's own hook, which would parse the bundle again.
                struct JunoPortentaTlsClient : arduino::MbedSSLClient {
                  const char* juno_host = nullptr;

                  JunoPortentaTlsClient() {
                    onBeforeConnect(mbed::callback(this, &JunoPortentaTlsClient::juno_configure));
                  }

                  int juno_configure() {
                    TLSSocket* tls = static_cast<TLSSocket*>(getSocket());
                    if (tls == nullptr) return -1;
                    if (juno_host != nullptr) tls->set_hostname(juno_host);
                    tls->set_ca_chain(juno_portenta_ca_chain());
                    return 0;
                  }
                };

                struct JunoPortentaHttpsClient : WiFiSSLClient {
                  // Run with the runtime held, before the connect leaves it: the clock and the shared roots are set
                  // up once, by whichever connection comes first, and neither may be set up by two at a time.
                  friend bool juno_http_prepare(JunoPortentaHttpsClient&) {
                    return juno_portenta_tls_clock() && juno_portenta_ca_chain() != nullptr;
                  }

                  void newMbedClient() override {
                    client.reset(new JunoPortentaTlsClient());
                    client->setNetwork(getNetwork());
                  }

                  // Every certificate in the peer's chain must be within its validity dates. The prebuilt Mbed TLS
                  // date helpers answer "not past" for every date, so the dates are compared here, as YYYYMMDDhhmmss.
                  bool juno_certificates_current() {
                    if (!client) return false;
                    TLSSocket* tls = static_cast<TLSSocket*>(client->getSocket());
                    if (tls == nullptr) return false;
                    const mbedtls_x509_crt* chain = mbedtls_ssl_get_peer_cert(tls->get_ssl_context());
                    if (chain == nullptr) return false;
                    time_t nowSeconds = time(nullptr);
                    struct tm now;
                    gmtime_r(&nowSeconds, &now);
                    uint64_t current = juno_time_key(now.tm_year + 1900, now.tm_mon + 1, now.tm_mday, now.tm_hour,
                        now.tm_min, now.tm_sec);
                    for (const mbedtls_x509_crt* crt = chain; crt != nullptr; crt = crt->next) {
                      if (juno_time_key(crt->valid_to.year, crt->valid_to.mon, crt->valid_to.day, crt->valid_to.hour,
                              crt->valid_to.min, crt->valid_to.sec) < current) {
                        juno_tls_set_error(JUNO_TLS_ERROR_CERTIFICATE_EXPIRED);
                        return false;
                      }
                      if (juno_time_key(crt->valid_from.year, crt->valid_from.mon, crt->valid_from.day,
                              crt->valid_from.hour, crt->valid_from.min, crt->valid_from.sec) > current) {
                        juno_tls_set_error(JUNO_TLS_ERROR_CERTIFICATE_NOT_YET_VALID);
                        return false;
                      }
                    }
                    return true;
                  }

                  bool juno_spki_matches() {
                    if (!juno_tls_spki_pinning_configured() || !client) return true;
                    TLSSocket* tls = static_cast<TLSSocket*>(client->getSocket());
                    const mbedtls_x509_crt* peer = tls == nullptr ? nullptr
                        : mbedtls_ssl_get_peer_cert(tls->get_ssl_context());
                    uint8_t der[1024];
                    // Mbed TLS 2.x declares the key non-const although it only reads it; the peer cert is const.
                    int written = peer == nullptr ? 0 : mbedtls_pk_write_pubkey_der(
                        const_cast<mbedtls_pk_context*>(&peer->pk), der, sizeof(der));
                    uint8_t digest[32];
                    if (written <= 0 || mbedtls_sha256_ret(der + sizeof(der) - written, written, digest, 0) != 0
                        || !juno_tls_spki_matches(digest)) {
                      juno_tls_set_error(JUNO_TLS_ERROR_PIN_MISMATCH);
                      return false;
                    }
                    return true;
                  }

                  int connect(const char* host, uint16_t port) override {
                    if (!juno_portenta_tls_clock()) {
                      juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TIME);
                      return 0;
                    }
                    if (juno_portenta_ca_chain() == nullptr) {
                      juno_tls_set_error(JUNO_TLS_ERROR_UNTRUSTED_ROOT);
                      return 0;
                    }
                    if (!client) newMbedClient();
                    static_cast<JunoPortentaTlsClient*>(client.get())->juno_host = host;
                    if (WiFiSSLClient::connect(host, port) != 1) {
                      juno_tls_set_error(JUNO_TLS_ERROR_HANDSHAKE);
                      return 0;
                    }
                    if (juno_certificates_current() && juno_spki_matches()) {
                      juno_tls_set_error(JUNO_TLS_OK);
                      return 1;
                    }
                    stop();
                    return 0;
                  }
                };
                """.replace("${HOST}", server.host()).replace("${PORT}", Integer.toString(server.port()));
    }

    /**
     * The Portenta's HTTPS adapter already installs runtime trust anchors through {@link #httpsTrustHelpers}; it must
     * not inherit the UNO R4's {@code WiFiSSLClient.setCACert} variant from {@link RenesasCoreRuntime}.
     */
    @Override
    public String httpsHelpers(HttpsTrust trust) {
        return httpsHelpers();
    }

    @Override
    public String httpsTrustHelpers() {
        return """
                // The shared chain is built once from the bundled roots, so a custom CA cannot replace it at runtime;
                // a context without one (an SPKI-pinning context, say) keeps those roots and is accepted.
                extern "C" int32_t juno_http_set_trusted_certificate(const uint8_t* certificate, int32_t) {
                  if (certificate == nullptr) return 1;
                  juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TRUST);
                  return 0;
                }
                extern "C" int32_t juno_http_set_spki_pins(const uint8_t* primary, int32_t primaryLength,
                    const uint8_t* backup, int32_t backupLength) {
                  return juno_tls_configure_spki_pins(primary, primaryLength, backup, backupLength) ? 1 : 0;
                }
                """;
    }

    /**
     * Four requests in flight, as on the ESP32 cores: with the trusted roots parsed once and shared, a TLS session costs
     * only its own buffers, and the Mbed heap has room for four of them; a fifth waits for a lease.
     */
    @Override
    public int maxConcurrentHttpRequests() {
        return 4;
    }

    @Override
    public String httpsClientDeclaration() {
        return "JunoPortentaHttpsClient client;";
    }

    /**
     * Smtp's STARTTLS on Mbed: a TCP socket that a TLS wrapper takes over in place once the server accepts STARTTLS. The
     * Arduino WiFiSSLClient starts TLS from the first byte, and ESP_SSLClient is a BearSSL client the Mbed core does not
     * link. The server's chain is checked against the same roots as HTTPS, and the host name must match.
     */
    @Override
    public String smtpStarttlsInclude() {
        return "#include <netsocket/TCPSocket.h>\n#include <netsocket/TLSSocketWrapper.h>\n";
    }

    @Override
    public String smtpStarttlsHelpers() {
        return trustedRoots.definition() + """
                struct JunoMbedSmtpClient {
                  TCPSocket tcp;
                  TLSSocketWrapper tls;
                  const char* host = nullptr;
                  nsapi_error_t trust = NSAPI_ERROR_OK;
                  int peeked = -1;
                  bool open = false;
                  bool secure = false;

                  JunoMbedSmtpClient() : tls(&tcp, nullptr, TLSSocketWrapper::TRANSPORT_KEEP) {}

                  // The greeting and the STARTTLS reply travel in clear text; everything after the handshake uses TLS.
                  Socket* active() {
                    return secure ? static_cast<Socket*>(&tls) : static_cast<Socket*>(&tcp);
                  }

                  bool connect(const char* name, uint16_t port) {
                    host = name;
                    NetworkInterface* network = WiFi.getNetwork();
                    SocketAddress address;
                    if (network->gethostbyname(name, &address) != NSAPI_ERROR_OK) return false;
                    address.set_port(port);
                    if (tcp.open(network) != NSAPI_ERROR_OK) return false;
                    tcp.set_timeout(15000);
                    open = tcp.connect(address) == NSAPI_ERROR_OK;
                    return open;
                  }

                  void setCAChain(mbedtls_x509_crt* chain) {
                    if (chain == nullptr) {
                      trust = NSAPI_ERROR_PARAMETER;
                      return;
                    }
                    tls.set_ca_chain(chain);
                  }

                  bool connectSSL() {
                    if (trust != NSAPI_ERROR_OK) return false;
                    tls.set_hostname(host);
                    for (int attempt = 0; attempt < 200; attempt++) {
                      nsapi_error_t err = tls.connect();
                      if (err == NSAPI_ERROR_OK || err == NSAPI_ERROR_IS_CONNECTED) {
                        secure = true;
                        return true;
                      }
                      if (err != NSAPI_ERROR_IN_PROGRESS && err != NSAPI_ERROR_ALREADY) return false;
                      delay(100);
                    }
                    return false;
                  }

                  size_t print(const char* text) {
                    size_t length = strlen(text);
                    size_t sent = 0;
                    active()->set_timeout(15000);
                    while (sent < length) {
                      nsapi_size_or_error_t count = active()->send(text + sent, length - sent);
                      if (count <= 0) {
                        open = false;
                        break;
                      }
                      sent += static_cast<size_t>(count);
                    }
                    return sent;
                  }

                  int available() {
                    if (peeked >= 0) return 1;
                    if (!open) return 0;
                    active()->set_timeout(0);
                    uint8_t value = 0;
                    nsapi_size_or_error_t count = active()->recv(&value, 1);
                    if (count == 1) {
                      peeked = value;
                      return 1;
                    }
                    if (count != NSAPI_ERROR_WOULD_BLOCK) open = false;
                    return 0;
                  }

                  int read() {
                    if (available() == 0) return -1;
                    int value = peeked;
                    peeked = -1;
                    return value;
                  }

                  bool connected() const {
                    return open;
                  }

                  void stop() {
                    if (secure) tls.close();
                    tcp.close();
                    open = false;
                  }
                };
                """;
    }

    @Override
    public String smtpStarttlsClient() {
        return "JunoMbedSmtpClient client;";
    }

    @Override
    public String smtpStarttlsTrust() {
        return "client.setCAChain(juno_portenta_ca_chain());";
    }

    @Override
    public WatchdogRuntime watchdog(int timeoutMillis) {
        return new WatchdogRuntime("#include <mbed.h>\n",
                "mbed::Watchdog::get_instance().start(" + timeoutMillis + "u);",
                "mbed::Watchdog::get_instance().kick();", timeoutMillis);
    }

    @Override
    public String uuidRandomHelpers() {
        return runtimeSource.load("mbed/uuid-random.cpp");
    }

    /**
     * The core's USBHID library, named through {@code PluggableUSBHID.h} first: a bare {@code <USBMouse.h>} resolves to
     * Mbed OS's own {@code drivers/usb} copy, whose mouse never joins the core's composite USB device, so the host sees
     * only the serial port and no mouse.
     */
    @Override
    public String mouseIncludes() {
        return "#include <PluggableUSBHID.h>\n#include <USBMouse.h>\n";
    }

    @Override
    public String mouseHelpers() {
        return """
                static USBMouse juno_portenta_mouse;
                class JunoPortentaMouse {
                 public:
                  void begin() {}
                  void move(signed char x, signed char y) { juno_portenta_mouse.move(x, y); }
                };
                static JunoPortentaMouse Mouse;
                """;
    }

    @Override
    public boolean preemptsAsynchronously() {
        return false;
    }

    /**
     * The Arduino {@code yield()} drives the Cortex-M7's Mbed kernel, which code on the Cortex-M4 must not enter; the
     * runtime's own safepoints keep both cores serviced, as in the assembly backend's code.
     */
    @Override
    public boolean yieldsOnUnarmedBackedges() {
        return false;
    }

    /** Every Juno thread is an Mbed RTOS thread with a stack of its own, so a blocking call can let the others run. */
    @Override
    public boolean releasesDuringNativeCalls() {
        return true;
    }

    @Override
    public String threadIncludes() {
        return "#include <mbed.h>\n#include <new>\n";
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config) {
        return threadRuntime.mbedPort(config.threadStackBytes());
    }

    /** The Cortex-M7 and, with {@code -Djuno.carriers=2}, the Cortex-M4 running Juno's carrier image. */
    @Override
    public int carrierCount() {
        return ArduinoCore.MBED_PORTENTA.carrierCount();
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config, int carrierCount) {
        return threadRuntime.mbedPort(config.threadStackBytes(), carrierCount);
    }

    /** With two carriers, safepoints ask the port: each core reads its own cycle counter, without the runtime lock. */
    @Override
    public boolean asksPortForSlices(int carrierCount) {
        return carrierCount > 1;
    }

    /** With two carriers, a thread on the M4 hands every call to the board's libraries to the M7 through it. */
    @Override
    public Optional<String> nativeCallDispatcher(int carrierCount) {
        return carrierCount > 1 ? Optional.of("juno_native_dispatch") : Optional.empty();
    }

    /** With two carriers, double arithmetic on the M4, which has no double-precision FPU, runs libgcc's routines. */
    @Override
    public Optional<String> doubleHelpers(int carrierCount) {
        return carrierCount > 1 ? Optional.of(runtimeSource.load("mbed/double-dual.cpp")) : Optional.empty();
    }

    /**
     * With two carriers the flash splits 1.5 MB M7 + 0.5 MB M4 instead of the core's default 1 MB + 1 MB: the M4 image
     * is only a carrier, and a large program such as DOOM does not fit in the 768 KB the default leaves the M7 sketch.
     * Both images build with the same split, so the M7 starts the M4 image where it is uploaded.
     */
    @Override
    public String fqbnOptions(int carrierCount) {
        return dualCarrier(carrierCount, ",split=75_25");
    }

    /** With two carriers, main's setup() starts the M4 carrier image before it runs main. */
    @Override
    public String mainLauncher(int carrierCount) {
        return dualCarrier(carrierCount, "juno_launch_main");
    }

    @Override
    public Optional<CoprocessorImage> coprocessorImage(int carrierCount) {
        return carrierCount > 1
                ? Optional.of(new CoprocessorImage(threadRuntime.mbedM4Carrier(), ",target_core=cm4"))
                : Optional.empty();
    }

    /**
     * The link both carrier images share, the M7's cache acquire, and the stop-the-world flags placed in the link,
     * which the M7 does not cache: emitted before every other dual-carrier part of the runtime.
     */
    @Override
    public Optional<String> carrierGcState() {
        return Optional.of(threadRuntime.mbedLink() + """

                // The M7 caches RAM write-through and the M4 has no cache, so the M4 always reads what the M7 wrote, but
                // the M7 may read a stale copy of what the M4 wrote. Wherever it may next read such data (taking the
                // runtime lock from the M4, a volatile load, a wake-up, a collection) it drops every cached line. On
                // the M4 this does nothing.
                extern "C" void juno_cache_acquire() {
                  if (juno_physical_core() == 0u) SCB_CleanInvalidateDCache();
                }

                // juno_cache_acquire for generated code before a volatile load, whose address is already in a
                // register: it keeps every register and the flags.
                __asm__(R"(
                    .pushsection .text
                    .syntax unified
                    .thumb
                    .global juno_cache_acquire_saving
                    .type juno_cache_acquire_saving, %function
                    .thumb_func
                juno_cache_acquire_saving:
                    push {r0, r1, r2, r3, r12, lr}
                    mrs r0, apsr
                    push {r0, r1}
                    bl juno_cache_acquire
                    pop {r0, r1}
                    msr apsr_nzcvq, r0
                    pop {r0, r1, r2, r3, r12, lr}
                    bx lr
                    .popsection
                )");

                #define juno_carrier_in_java (juno_m4_link->gcInJava)
                #define juno_carrier_parked (juno_m4_link->gcParked)
                #define juno_gc_stopping (juno_m4_link->gcStopping)""");
    }

    /** A collection on the M7 may scan objects the M4 changed: the M7 drops its cached copies once the M4 is stopped. */
    @Override
    public String worldStoppedStatement() {
        return "\n  juno_cache_acquire();";
    }

    @Override
    public String volatileLoadFence(int carrierCount) {
        return dualCarrier(carrierCount, "bl juno_cache_acquire_saving");
    }

    /** The plain {@code juno_cache_acquire}: an LLVM call keeps the registers it needs on its own. */
    @Override
    public Optional<String> volatileLoadAcquireFunction(int carrierCount) {
        return carrierCount > 1 ? Optional.of("juno_cache_acquire") : Optional.empty();
    }

    @Override
    public String runtimeLock() {
        return """
                #include "rtx_os.h"

                // The carrier the calling code runs for. The M4's threads are carrier 1, and so is an M7 worker while it
                // runs a native call for one of them (thread-port-dual.cpp): the call then sees that thread's runtime
                // state. RTX keeps the running thread's name pointer, so the check reads memory and makes no kernel call.
                static const char juno_call_worker_name[] = "juno-m4-call";

                extern "C" uint32_t juno_port_carrier_id() {
                  if (juno_physical_core() != 0u) return 1u;
                  const osRtxThread_t* running = osRtxInfo.thread.run.curr;
                  return running != nullptr && running->name == juno_call_worker_name ? 1u : 0u;
                }

                // Recursive lock shared by the two carriers, on a hardware semaphore, its state in the link. A carrier
                // owns it; the semaphore is taken and released by the core that runs the carrier at the time. The M7
                // drops its cached copies when it takes the lock after the M4 last released it.
                extern "C" bool juno_runtime_owned() {
                  return juno_m4_link->runtimeOwner == juno_port_carrier_id() + 1u;
                }

                extern "C" void juno_runtime_enter() {
                  uint32_t carrier = juno_port_carrier_id();
                  if (juno_m4_link->runtimeOwner == carrier + 1u) {
                    juno_m4_link->runtimeDepth = juno_m4_link->runtimeDepth + 1u;
                    return;
                  }
                  uint32_t core = juno_physical_core();
                  while (!juno_hsem_try(JUNO_HSEM_RUNTIME, core)) {
                    juno_gc_lock_wait();
                    // The holder may be another M7 thread: give it the core. Never on the M4, whose kernel is not
                    // this image's.
                    if (core == 0u) yield();
                  }
                  if (core == 0u && juno_m4_link->runtimeLastCore != 0u) juno_cache_acquire();
                  juno_m4_link->runtimeCore = core;
                  juno_m4_link->runtimeOwner = carrier + 1u;
                  juno_m4_link->runtimeDepth = 1u;
                }

                extern "C" void juno_runtime_exit() {
                  uint32_t carrier = juno_port_carrier_id();
                  if (juno_m4_link->runtimeOwner == carrier + 1u && juno_m4_link->runtimeDepth != 0u) {
                    juno_m4_link->runtimeDepth = juno_m4_link->runtimeDepth - 1u;
                    if (juno_m4_link->runtimeDepth == 0u) {
                      juno_m4_link->runtimeOwner = 0u;
                      uint32_t core = juno_m4_link->runtimeCore;
                      juno_m4_link->runtimeLastCore = core;
                      juno_hsem_release(JUNO_HSEM_RUNTIME, core);
                    }
                  }
                }
                """;
    }

    @Override
    public String memoryBarrierInstruction() {
        return "dmb";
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
    public int builtinLedPin() {
        return 24;
    }

    @Override
    public String ledMatrixType() {
        throw unsupported("an LED matrix");
    }

    @Override
    public String gpioFunction(String arduinoFunction) {
        return arduinoFunction.equals("pinMode") ? "juno_pin_mode" : arduinoFunction;
    }

    @Override
    public int ledMatrixColumns() {
        throw unsupported("an LED matrix");
    }

    @Override
    public String parallelBusHelpers() {
        throw unsupported("ParallelBus");
    }

    @Override
    public String gpioAnalogPins() {
        return "15, 16, 17, 18, 19, 20";
    }

    @Override
    public String yieldFunction() {
        return """
                // The Arduino Mbed core provides yield(); the generated assembly's `bl yield` reaches it directly.
                // Portenta's pinMode overload has C++ linkage, so expose the Arduino-pin overload to the assembly ABI.
                extern "C" void juno_pin_mode(int32_t pin, int32_t mode) {
                  pinMode(static_cast<pin_size_t>(pin), static_cast<PinMode>(mode));
                }
                """;
    }

    /**
     * The Mbed core's {@code yield()} is a strong definition, so a {@code @Watchdog} sketch cannot override it as the
     * other cores' glue does, and nothing would feed the watchdog: every program reset after its timeout. The
     * watchdog sketch feeds it in {@code juno_watchdog_yield()} instead, which the generated backedges call and the
     * runtime's own {@code yield()} calls (thread backedges, monitor waits) are renamed to.
     */
    @Override
    public String watchdogYieldFunction() {
        return yieldFunction() + """
                extern "C" void juno_watchdog_refresh();
                extern "C" void juno_watchdog_yield() {
                  juno_watchdog_refresh();
                  yield();
                }
                #define yield() juno_watchdog_yield()
                """;
    }

    @Override
    public String backedgeYieldSymbol(boolean watchdog) {
        return watchdog ? "juno_watchdog_yield" : "yield";
    }

    private CompileException unsupported(String feature) {
        return Architecture.THUMB2.unsupported(feature + " on the Portenta H7");
    }

    /** {@code text} when threads run on more than one carrier, else {@code ""}. */
    private static String dualCarrier(int carrierCount, String text) {
        return carrierCount > 1 ? text : "";
    }
}
