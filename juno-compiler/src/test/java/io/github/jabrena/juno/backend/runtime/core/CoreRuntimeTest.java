package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.RuntimeConfig;
import io.github.jabrena.juno.RuntimeLimits;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.board.ArduinoCore;
import io.github.jabrena.juno.board.Board;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

@DisplayName("Per-core runtime implementations")
class CoreRuntimeTest {
    private final CoreRuntimes coreRuntimes = new CoreRuntimes();

    @Test
    @DisplayName("dual-core ports, the Portenta H7 included, expose two carriers and all other cores expose one")
    void shouldReportCarrierCountFromTheCoreRuntime() {
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).carrierCount()).isEqualTo(2);
        assertThat(coreRuntimes.of(ArduinoCore.ESP32_CAM).carrierCount()).isEqualTo(2);
        assertThat(coreRuntimes.of(ArduinoCore.M5STACK_ESP32).carrierCount()).isEqualTo(2);
        assertThat(coreRuntimes.of(ArduinoCore.RP2350).carrierCount()).isEqualTo(2);
        assertThat(coreRuntimes.of(ArduinoCore.RENESAS_UNO).carrierCount()).isEqualTo(1);
        assertThat(coreRuntimes.of(ArduinoCore.MBED_PORTENTA).carrierCount()).isEqualTo(2);
        assertThat(coreRuntimes.of(ArduinoCore.CLASSIC_AVR).carrierCount()).isEqualTo(1);
        assertThat(coreRuntimes.of(ArduinoCore.ZEPHYR).carrierCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Single-carrier core port selection remains byte-identical")
    void shouldKeepTheOriginalPortForSingleCarrierCores() {
        for (ArduinoCore core : new ArduinoCore[] {
                ArduinoCore.RENESAS_UNO, ArduinoCore.MBED_PORTENTA, ArduinoCore.CLASSIC_AVR, ArduinoCore.ZEPHYR
        }) {
            CoreRuntime runtime = coreRuntimes.of(core);
            assertThat(runtime.threadPort(resolvedFor(core), 1)).isEqualTo(runtime.threadPort(resolvedFor(core)));
        }
    }

    @Test
    @DisplayName("The Renesas core calls delay directly")
    void shouldCallTheRenesasDelayFunctionsDirectly() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(new String[] {runtime.delayMillisFunction(), runtime.delayMicrosFunction()})
                .containsExactly("delay", "delayMicroseconds");
    }

    @Test
    @DisplayName("The Renesas core includes WiFiS3 for Wi-Fi")
    void shouldIncludeWiFiS3ForTheRenesasCore() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(runtime.wifiIncludes(true)).isEqualTo("#include <WiFiS3.h>\n");
    }

    @Test
    @DisplayName("The Renesas core provides the WiFi begin and local IP helpers")
    void shouldProvideTheRenesasWifiHelpers() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(runtime.wifiHelpers()).contains("WiFi.begin(ssid, password)", "WiFi.localIP()");
    }

    @Test
    @DisplayName("The Portenta core uses the Mbed WiFi header and AP overload")
    void shouldUseTheMbedPortentaWifiApi() {
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.MBED_PORTENTA);

        assertThat(runtime.wifiIncludes(false)).isEqualTo("#include <WiFi.h>\n");
        assertThat(runtime.wifiHelpers()).contains("WiFi.begin(ssid, password)", "WiFi.beginAP(ssid, \"\")")
                .doesNotContain("WiFi.beginAP(ssid);");
        assertThat(runtime.i2cBus()).isEqualTo("Wire1");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiterString = "=>", value = {
        "RENESAS_UNO   => if (WiFi.status() == WL_AP_LISTENING || WiFi.status() == WL_AP_CONNECTED) WiFi.end();",
        "RP2350        => WiFi.disconnectAP();",
        "ESP32         => if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);",
        "ESP32_CAM     => if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);",
        "M5STACK_ESP32 => if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);",
        "M5STACK_CHAIN_CAPTAIN => if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);",
        "ESP32_S3      => if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);"})
    @DisplayName("Each Wi-Fi core ends the access point with its own library's call")
    void shouldEndTheAccessPointWithTheCoreLibrary(ArduinoCore core, String endAccessPoint) {
        // When
        String helpers = coreRuntimes.of(core).wifiHelpers();

        // Then
        assertThat(helpers).contains("extern \"C\" void juno_wifi_end_ap() {\n  " + endAccessPoint + "\n}")
                .doesNotContain("${JUNO_WIFI_");
    }

    @Test
    @DisplayName("The Portenta stops its access point and hands the network calls to the station before it joins")
    void shouldEndTheMbedAccessPointBeforeJoining() {
        // When
        String helpers = coreRuntimes.of(ArduinoCore.MBED_PORTENTA).wifiHelpers();

        // Then
        assertThat(helpers).contains("""
                extern "C" void juno_wifi_begin(const char* ssid, const char* password) {
                  juno_wifi_listen_for(ssid);
                  juno_wifi_end_ap();
                  WiFi.begin(ssid, password);
                }
                """, """
                extern "C" void juno_wifi_end_ap() {
                  if (WiFi.status() == WL_AP_LISTENING || WiFi.status() == WL_AP_CONNECTED) {
                    WiFi.disconnect();
                    WiFi.end();
                  }
                }
                """).doesNotContain("${JUNO_WIFI_");
    }

    @Test
    @DisplayName("The Pico 2 W joins a network beside its access point instead of opening another access point")
    void shouldJoinBesideThePicoAccessPoint() {
        // When
        String helpers = coreRuntimes.of(ArduinoCore.RP2350).wifiHelpers();

        // Then
        assertThat(helpers).contains("""
                  if (WiFi.getMode() == WIFI_AP) WiFi.mode(WIFI_AP_STA);
                  WiFi.begin(ssid, password);
                """, """
                  WiFi.disconnectAP();
                  if (WiFi.status() != WL_CONNECTED) WiFi.disconnect();
                """);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = ArduinoCore.class, names = {"RENESAS_UNO", "RP2350", "ESP32", "ESP32_CAM", "M5STACK_ESP32",
            "ESP32_S3", "MBED_PORTENTA"})
    @DisplayName("Each Wi-Fi core scans networks and reports a network begin() did not hear on 2.4 GHz")
    void shouldScanNetworksAndReportAnUnheardNetwork(ArduinoCore core) {
        // When
        String helpers = coreRuntimes.of(core).wifiHelpers();

        // Then
        assertThat(helpers).contains("extern \"C\" int32_t juno_wifi_scan_networks()",
                "extern \"C\" int32_t juno_wifi_scanned_ssid(int32_t index, uint8_t* name, int32_t capacity)",
                "extern \"C\" int32_t juno_wifi_scanned_rssi(int32_t index)",
                "extern \"C\" int32_t juno_wifi_scanned_channel(int32_t index)",
                "extern \"C\" int32_t juno_wifi_scanned_band(int32_t index)",
                "extern \"C\" int32_t juno_wifi_scanned_security(int32_t index)",
                "return juno_wifi_scanned_band(index) == 2400 && juno_wifi_scanned_security(index) != 2 ? 1 : 0;",
                "return channel <= 14 ? 2400 : 5000;",
                // Wifi.STATUS_SSID_NOT_FOUND, only while not connected
                "WL_CONNECTED && juno_wifi_ssid_missing) {\n    return 1;");
        // begin() scans first, then joins anyway so a hidden network still connects
        assertThat(helpers.substring(helpers.indexOf("void juno_wifi_begin(const char* ssid")))
                .containsSubsequence("  juno_wifi_listen_for(ssid);\n", "  WiFi.begin(ssid, password);\n}");
    }

    @ParameterizedTest(name = "{0}: {1} HTTP exchanges in flight")
    @CsvSource({"RENESAS_UNO, 2", "RP2350, 4", "ESP32, 4", "ESP32_CAM, 4", "M5STACK_ESP32, 4", "MBED_PORTENTA, 4"})
    @DisplayName("Each Wi-Fi core allows the HTTP exchanges in flight that were measured on its board")
    void shouldAllowTheMeasuredHttpLeases(ArduinoCore core, int leases) {
        assertThat(coreRuntimes.of(core).maxConcurrentHttpRequests()).isEqualTo(leases);
    }

    @Test
    @DisplayName("The Portenta core supplies native HTTPS server, watchdog, UUID and HID adapters")
    void shouldProvidePortentaOptionalRuntimeAdapters() {
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.MBED_PORTENTA);

        assertThat(runtime.httpsServerTransport()).contains("mbedtls_ssl_config", "WiFiServer");
        assertThat(runtime.httpsHelpers()).contains("mbedtls_x509_crt_parse_der_nocopy", "set_ca_chain(juno_portenta_ca_chain())")
                .doesNotContain("R\"JUNO_CA(");
        assertThat(runtime.maxConcurrentHttpRequests()).isEqualTo(4);
        assertThat(runtime.httpsClientDeclaration()).isEqualTo("JunoPortentaHttpsClient client;");
        assertThat(runtime.smtpStarttlsInclude()).contains("netsocket/TLSSocketWrapper.h");
        assertThat(runtime.smtpStarttlsHelpers()).contains("struct JunoMbedSmtpClient", "TRANSPORT_KEEP",
                "JUNO_PORTENTA_TRUST_ROOTS", "juno_portenta_ca");
        assertThat(runtime.smtpStarttlsClient()).isEqualTo("JunoMbedSmtpClient client;");
        assertThat(runtime.smtpStarttlsTrust()).isEqualTo("client.setCAChain(juno_portenta_ca_chain());");
        assertThat(runtime.watchdog(1000).begin()).contains("Watchdog::get_instance().start");
        assertThat(runtime.uuidRandomHelpers()).contains("mbedtls_hardware_poll");
        assertThat(runtime.mouseIncludes()).isEqualTo("#include <PluggableUSBHID.h>\n#include <USBMouse.h>\n");
        assertThat(runtime.mouseHelpers()).contains("USBMouse", "void begin() {}");
    }

    @Test
    @DisplayName("The Portenta core uses an Mbed RTOS carrier for Juno threads")
    void shouldUseTheMbedRtosCarrierForPortentaThreads() {
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.MBED_PORTENTA);

        assertThat(runtime.threadIncludes()).contains("#include <mbed.h>");
        assertThat(runtime.preemptsAsynchronously()).isFalse();
        assertThat(runtime.threadPort(resolvedFor(ArduinoCore.MBED_PORTENTA)))
                .contains("Portenta H7 Mbed RTOS port", "rtos::Thread", "rtos::Semaphore", "JUNO_THREAD_STACK_BYTES");
    }

    @Test
    @DisplayName("The Renesas core declares its UDP socket and SSL client")
    void shouldDeclareTheRenesasUdpSocketAndSslClient() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(new String[] {
                runtime.udpDeclaration(), runtime.httpsInclude(), runtime.httpsClientDeclaration()})
                .containsExactly("static WiFiUDP juno_udp;", "#include <WiFiSSLClient.h>\n",
                        "WiFiSSLClient client;");
    }

    @Test
    @DisplayName("Every ESP32 core hashes the pinned key through a macro that fits mbedTLS 2 and 3")
    void shouldHashThePinnedKeyOnEitherMbedTlsVersion() {
        for (ArduinoCore core : new ArduinoCore[] {
                ArduinoCore.ESP32, ArduinoCore.ESP32_S3, ArduinoCore.ESP32_CAM, ArduinoCore.M5STACK_ESP32
        }) {
            CoreRuntime runtime = coreRuntimes.of(core);

            assertThat(runtime.httpsInclude()).as(core.name())
                    .contains("#include \"mbedtls/version.h\"", "#if MBEDTLS_VERSION_MAJOR >= 3",
                            "mbedtls_sha256(input, length, output, 0)", "mbedtls_sha256_ret(input, length, output, 0)");
            assertThat(runtime.httpsHelpers()).as(core.name())
                    .contains("JUNO_SHA256(der + sizeof(der) - written, written, digest)")
                    .doesNotContain("mbedtls_sha256_ret(");
        }
    }

    @Test
    @DisplayName("The Renesas core needs no SSL helper code")
    void shouldNeedNoSslHelpersOnTheRenesasCore() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(runtime.httpsHelpers()).isEmpty();
    }

    @Test
    @DisplayName("The Renesas core gets a USB-servicing yield")
    void shouldGiveTheRenesasCoreAUsbServicingYield() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(runtime.yieldFunction()).contains("extern \"C\" void yield()", "${JUNO_WATCHDOG_REFRESH}")
                .doesNotContain("juno_delay");
    }

    @Test
    @DisplayName("The classic AVR core exposes its delay functions")
    void shouldExposeTheClassicAvrDelayFunctions() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(new String[] {runtime.delayMillisFunction(), runtime.delayMicrosFunction()})
                .containsExactly("juno_delay_millis", "juno_delay_micros");
    }

    @Test
    @DisplayName("The classic AVR core uses the UNO R3 built-in LED on pin 13")
    void shouldUseTheUnoR3BuiltinLedOnPin13() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(runtime.builtinLedPin()).isEqualTo(13);
    }

    @Test
    @DisplayName("The classic AVR core drives the parallel bus through port registers")
    void shouldDriveTheParallelBusThroughPortRegistersOnAvr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(runtime.parallelBusHelpers())
                .contains("portOutputRegister(portId)", "digitalPinToBitMask(pin)", "volatile uint8_t*");
    }

    @Test
    @DisplayName("The classic AVR core uses the hardware SPI SD driver")
    void shouldUseTheHardwareSpiSdDriverOnAvr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(runtime.sdHelpers(2, 8, 32, 64, 96))
                .contains("juno_sd.begin(chipSelectPin)")
                .doesNotContain("JunoSdSoftSpiDriver");
    }

    @Test
    @DisplayName("The classic AVR core has no yield function")
    void shouldHaveNoYieldFunctionOnAvr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(runtime.yieldFunction()).isEmpty();
    }

    @Test
    @DisplayName("The classic AVR core has its own watchdog sequence")
    void shouldProvideTheClassicAvrWatchdogSequence() {
        assertThat(coreRuntimes.of(ArduinoCore.CLASSIC_AVR).watchdog(3000))
                .extracting("includes", "begin", "refresh", "effectiveTimeoutMillis")
                .containsExactly("#include <avr/wdt.h>\n", "wdt_enable(WDTO_4S);", "wdt_reset();", 4000);
    }


    @Test
    @DisplayName("The Renesas core has its own watchdog sequence")
    void shouldProvideTheRenesasWatchdogSequence() {
        assertThat(coreRuntimes.of(ArduinoCore.RENESAS_UNO).watchdog(3000))
                .extracting("includes", "begin", "refresh", "effectiveTimeoutMillis")
                .containsExactly("#include <WDT.h>\n", "WDT.begin(3000u);", "WDT.refresh();", 3000);
    }

    @Test
    @DisplayName("The ESP32 task watchdog rounds milliseconds up to whole seconds and is fed only by a subscribed task")
    void shouldProvideTheEsp32WatchdogSequence() {
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).watchdog(3001))
                .extracting("includes", "begin", "refresh", "effectiveTimeoutMillis")
                .containsExactly("#include <esp_task_wdt.h>\n",
                        "esp_task_wdt_init(4u, true);\nesp_task_wdt_add(nullptr);",
                        "if (esp_task_wdt_status(nullptr) == ESP_OK) esp_task_wdt_reset();", 4000);
    }

    @Test
    @DisplayName("The ESP32 runtime-trust HTTPS helper does not embed the default CA bundle")
    void shouldOmitTheDefaultCaBundleWhenTrustIsLoadedAtRuntime() {
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ESP32);
        String helpers = runtime.httpsHelpers(HttpsTrust.PROGRAM);

        assertThat(runtime.httpsTrustHelpers()).contains("juno_https_pem_certificate_chain");
        assertThat(helpers).contains("setCACert(juno_runtime_trusted_ca);")
                .doesNotContain("juno_ca_bundle", "setCACertBundle");
    }

    @Test
    @DisplayName("A pinning program keeps the board's roots, and its certificate variable is declared only once")
    void shouldKeepTheRootsNextToProgramTrust() {
        for (ArduinoCore core : new ArduinoCore[] {
                ArduinoCore.ESP32, ArduinoCore.ESP32_S3, ArduinoCore.ESP32_CAM, ArduinoCore.M5STACK_ESP32,
                ArduinoCore.RP2350
        }) {
            CoreRuntime runtime = coreRuntimes.of(core);
            String roots = core == ArduinoCore.RP2350 ? "setTrustAnchors(juno_pico_anchors)" : "setCACertBundle(";

            assertThat(runtime.httpsHelpers(HttpsTrust.BOARD_AND_PROGRAM)).as(core.name()).contains(roots)
                    .doesNotContain("static const char* juno_runtime_trusted_ca");
            assertThat(runtime.httpsHelpers(HttpsTrust.BOARD)).as(core.name()).contains(roots)
                    .containsOnlyOnce("static const char* juno_runtime_trusted_ca");
        }
    }

    @Test
    @DisplayName("The Renesas runtime installs a caller-provided CA through WiFiS3")
    void shouldInstallRuntimeTrustOnRenesas() {
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        assertThat(runtime.httpsHelpers(HttpsTrust.PROGRAM)).contains("WiFiSSLClient", "setCACert(juno_runtime_trusted_ca)");
        assertThat(runtime.httpsTrustHelpers()).contains("juno_https_pem_certificate_chain",
                "juno_runtime_trusted_ca");
        assertThat(runtime.httpsClientDeclaration()).isEqualTo("WiFiSSLClient client;");
    }

    @Test
    @DisplayName("The Renesas thread port runs one carrier sized from the defaults")
    void shouldSizeTheRenesasThreadPortFromTheDefaults() {
        // When
        String renesas = coreRuntimes.of(ArduinoCore.RENESAS_UNO).threadPort(resolvedFor(ArduinoCore.RENESAS_UNO));

        // Then
        assertThat(renesas).contains("JUNO_SLOT_LIMIT = 0x7FFFFFFFu", "juno_carrier_stack[JUNO_THREAD_STACK_BYTES]",
                "JUNO_THREAD_STACK_BYTES = " + RuntimeLimits.MIN_THREAD_STACK_BYTES + "u").doesNotContain("JUNO_MAX_THREADS");
    }

    @Test
    @DisplayName("The RP2350 reuses the non-RTOS Thumb-2 carrier port")
    void shouldSizeTheRp2350ThreadPortFromTheDefaults() {
        // When
        CoreRuntime rp2350 = coreRuntimes.of(ArduinoCore.RP2350);
        String port = rp2350.threadPort(resolvedFor(ArduinoCore.RP2350));

        // Then
        assertThat(port).contains("juno_carrier_stack[JUNO_THREAD_STACK_BYTES]",
                "JUNO_THREAD_STACK_BYTES = 4096u", "juno_preempt_tick");
        assertThat(rp2350.preemptsAsynchronously()).isTrue();
    }

    @Test
    @DisplayName("The Renesas thread port takes the configured carrier stack")
    void shouldApplyTheConfiguredStackToTheRenesasThreadPort() {
        // Given
        ResolvedRuntimeConfig config = new RuntimeConfig(8192, OptionalInt.of(1536)).resolveFor(boardOf(ArduinoCore.RENESAS_UNO));

        // When
        String renesas = coreRuntimes.of(ArduinoCore.RENESAS_UNO).threadPort(config);

        // Then
        assertThat(renesas).contains("JUNO_THREAD_STACK_BYTES = 1536u");
    }

    @Test
    @DisplayName("The Zephyr core keeps its own delay wrappers")
    void shouldKeepItsOwnDelayWrappersOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(new String[] {runtime.delayMillisFunction(), runtime.delayMicrosFunction()})
                .containsExactly("juno_delay", "juno_delay_microseconds");
    }

    @Test
    @DisplayName("The Zephyr core wraps its delays in the yield function")
    void shouldWrapTheZephyrDelaysInItsYieldFunction() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.yieldFunction())
                .contains("extern \"C\" void " + runtime.delayMillisFunction() + "(uint32_t ms)",
                        "extern \"C\" void " + runtime.delayMicrosFunction() + "(uint32_t us)")
                .doesNotContain("void yield()");
    }

    @Test
    @DisplayName("The Zephyr core restores an SD chip select after SPI pin multiplexing")
    void shouldRestoreTheSdChipSelectOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.sdHelpers(2, 8, 32, 64, 96))
                .contains("SPI.begin(), pinMode(chipSelectPin, OUTPUT), digitalWrite(chipSelectPin, HIGH)",
                        "SHARED_SPI | USER_SPI_BEGIN", "SD_SCK_MHZ(25), &SPI");
    }

    @Test
    @DisplayName("The Zephyr core rejects a watchdog because its subsystem is not enabled")
    void shouldRejectAWatchdogOnZephyr() {
        // When & Then
        assertThatThrownBy(() -> coreRuntimes.of(ArduinoCore.ZEPHYR).watchdog(3000))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("Zephyr firmware does not enable its watchdog subsystem");
    }

    @Test
    @DisplayName("The Zephyr thread port runs one carrier sized from the defaults")
    void shouldSizeTheZephyrThreadPortFromTheDefaults() {
        // When
        String zephyr = coreRuntimes.of(ArduinoCore.ZEPHYR).threadPort(resolvedFor(ArduinoCore.ZEPHYR));

        // Then
        assertThat(zephyr).contains("JUNO_SLOT_LIMIT = 0x7FFFFFFFu", "juno_zephyr_carrier_stack",
                "JUNO_THREAD_STACK_BYTES = 4096u").doesNotContain("JUNO_MAX_THREADS");
    }

    @Test
    @DisplayName("The Zephyr thread port takes the configured carrier stack")
    void shouldApplyTheConfiguredStackToTheZephyrThreadPort() {
        // Given
        ResolvedRuntimeConfig config = new RuntimeConfig(8192, OptionalInt.of(1536)).resolveFor(boardOf(ArduinoCore.ZEPHYR));

        // When
        String zephyr = coreRuntimes.of(ArduinoCore.ZEPHYR).threadPort(config);

        // Then
        assertThat(zephyr).contains("JUNO_THREAD_STACK_BYTES = 1536u");
    }

    @Test
    @DisplayName("The Zephyr core connects web clients on threads of their own, since the router answers only at the end")
    void shouldConnectWebClientsOnThreadsOfTheirOwnOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.httpClientHelpers())
                .contains("class JunoTcpClient", "K_THREAD_STACK_ARRAY_DEFINE(juno_bridge_connector_stacks",
                        "\"tcp/connect\"", "\"tcp/connectSSL\"",
                        "using " + runtime.httpClientType() + " = JunoBridgeWebClient<false>;");
        assertThat(runtime.httpsClientDeclaration()).isEqualTo("JunoBridgeHttpsClient client;");
        assertThat(runtime.httpsInclude() + runtime.httpsHelpers()).isEmpty();
    }

    @Test
    @DisplayName("The Zephyr core hands the program's certificates to Linux and refuses key pins it cannot check")
    void shouldGiveLinuxTheCertificatesOfTheProgramOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.httpsTrustHelpers())
                .contains("juno_runtime_trusted_ca = reinterpret_cast<const char*>(certificate)")
                .containsPattern("juno_http_set_spki_pins\\([^)]*\\) \\{\\s*return 0;");
    }

    @Test
    @DisplayName("The Zephyr core accepts HTTP clients on its own thread, and only once a connection is queued")
    void shouldAcceptHttpClientsOnAThreadOfItsOwnOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.httpServerTransport())
                .contains("class JunoTcpClient", "K_THREAD_STACK_DEFINE(juno_http_acceptor_stack", "tcp/accept",
                        "bool hasClient() const", "juno_bridge_remember(JUNO_KEPT_LISTENER, listener)", "if (!ownQueued && !queueOwn())");
    }

    @Test
    @DisplayName("The Zephyr core ends TLS on the MCU with BearSSL, over the same listener, and shakes hands on its thread")
    void shouldServeHttpsWithBearSslOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.httpsServerTransport())
                .contains("#include <bearssl.h>", "class JunoBridgeServer", "#define JUNO_HTTP_ACCEPTOR_STACK_BYTES 8192",
                        "BR_OPT_NO_RENEGOTIATION", "take(juno_https_configured ? juno_https_shake_hands : nullptr)");
        assertThat(runtime.httpServerTransport()).contains("class JunoBridgeServer").doesNotContain("bearssl", "JunoHttpsServerClient");
    }

    @Test
    @DisplayName("The Zephyr core's UDP sockets remember their numbers, each in its own slot, for the next program")
    void shouldRememberTheUdpSocketsOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.udpDeclaration())
                .contains("juno_bridge_remember(slot, socket)", "static JunoBackgroundUdp juno_udp(JUNO_KEPT_UDP);");
        assertThat(runtime.sntpUdpDeclaration()).contains("static JunoBridgeUdp juno_sntp_udp(JUNO_KEPT_SNTP);");
    }

    @Test
    @DisplayName("On the Zephyr core a thread of its own carries a program's datagrams, but not SNTP's")
    void shouldCarryDatagramsOnAThreadOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.udpDeclaration()).contains("K_THREAD_STACK_DEFINE(juno_udp_stack", "k_thread_create(&thread");
        assertThat(runtime.sntpUdpDeclaration()).doesNotContain("JunoBackgroundUdp");
    }

    @Test
    @DisplayName("Every Zephyr program closes the listener a restart left in Linux before Serial starts the bridge")
    void shouldCloseTheListenerLeftByTheProgramBeforeOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.yieldFunction())
                .contains("void initVariant(void) {\n  juno_bridge_close_old_sockets();", "tcp/closeListener", "udp/close",
                        "JUNO_BRIDGE_MESSAGE_BYTES = 256u", "sent < JUNO_BRIDGE_MESSAGE_BYTES",
                        "ARDUINO_ROUTER_SERIAL");
    }

    @Test
    @DisplayName("The Zephyr core drives the UNO Q's own LED, 13-column matrix, flash header and entropy source")
    void shouldDescribeTheUnoQHardwareOnZephyr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ZEPHYR);

        // When & Then
        assertThat(runtime.builtinLedPin()).isEqualTo(50);
        assertThat(runtime.ledMatrixType()).isEqualTo("Arduino_LED_Matrix");
        assertThat(runtime.ledMatrixColumns()).isEqualTo(13);
        assertThat(runtime.flashHelpers()).contains("juno_memory_flash_used", "juno_memory_flash_capacity");
        assertThat(runtime.uuidRandomHelpers()).contains("juno_uuid_random_bytes", "z_impl_sys_csrand_get");
    }

    static Stream<Arguments> unsupportedEsp32Features() {
        return Stream.of(
                esp32Feature("an LED matrix", CoreRuntime::ledMatrixType),
                esp32Feature("an LED matrix", CoreRuntime::ledMatrixColumns),
                esp32Feature("ParallelBus", CoreRuntime::parallelBusHelpers),
                esp32Feature("flash usage queries", CoreRuntime::flashHelpers));
    }

    @Test
    @DisplayName("The ESP32 thread port runs FreeRTOS tasks on one 8 KiB carrier, preempted at safepoints")
    void shouldPortThreadsToFreeRtosTasksOnTheEsp32() {
        // Given
        CoreRuntime esp32 = coreRuntimes.of(ArduinoCore.ESP32);

        // When
        String port = esp32.threadPort(resolvedFor(ArduinoCore.ESP32));

        // Then
        assertThat(esp32.threadIncludes()).contains("#include <freertos/semphr.h>", "#include <freertos/task.h>");
        assertThat(port).contains("JUNO_SLOT_LIMIT = 0x7FFFFFFFu", "juno_esp32_carrier[JUNO_THREAD_STACK_BYTES]",
                "JUNO_THREAD_STACK_BYTES = 8192u", "xTaskCreateStaticPinnedToCore", "xSemaphoreTake", "juno_freeze")
                .doesNotContain("JUNO_MAX_THREADS");
        assertThat(esp32.preemptsAsynchronously()).isFalse();
    }

    @Test
    @DisplayName("The ESP32 dual-carrier port exposes a carrier id and gives each slot a heap-allocated task")
    void shouldPortThreadsToBothEsp32Carriers() {
        String port = coreRuntimes.of(ArduinoCore.ESP32).threadPort(resolvedFor(ArduinoCore.ESP32), 2);

        assertThat(port).contains("juno_port_carrier_id", "juno_slot_carrier", "xTaskCreatePinnedToCore",
                        "JUNO_INITIAL_SLOTS = 16u")
                .doesNotContain("juno_dual_stacks", "xTaskCreateStaticPinnedToCore", "${JUNO_");
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).runtimeLock())
                .contains("juno_runtime_owner", "portENTER_CRITICAL", "juno_runtime_depth");
    }

    @Test
    @DisplayName("The RP2350 dual-carrier path exposes the core-id hook")
    void shouldExposeTheRp2350CarrierId() {
        assertThat(coreRuntimes.of(ArduinoCore.RP2350).threadPort(resolvedFor(ArduinoCore.RP2350), 2))
                .contains("juno_port_carrier_id", "get_core_num");
        assertThat(coreRuntimes.of(ArduinoCore.RP2350).memoryBarrierInstruction()).isEqualTo("dmb ish");
    }

    @Test
    @DisplayName("The ESP32 core reuses the shared SdFat helpers on its default SPI pins")
    void shouldShareTheSdHelpersOnTheEsp32() {
        // Given
        CoreRuntime esp32 = coreRuntimes.of(ArduinoCore.ESP32);

        // When
        String helpers = esp32.sdHelpers(4, 16, 32, 64, 96);

        // Then
        assertThat(helpers).contains("static SdFat32 juno_sd;", "juno_sd.begin(juno_nano_pin(chipSelectPin))",
                "JUNO_SD_MAX_OPEN_FILES = 4;");
    }

    @Test
    @DisplayName("The ESP32 thread port takes the configured stack")
    void shouldApplyTheConfiguredStackToTheEsp32ThreadPort() {
        // Given
        ResolvedRuntimeConfig config = new RuntimeConfig(8192, OptionalInt.of(4096)).resolveFor(boardOf(ArduinoCore.ESP32));

        // When
        String port = coreRuntimes.of(ArduinoCore.ESP32).threadPort(config);

        // Then
        assertThat(port).contains("JUNO_THREAD_STACK_BYTES = 4096u");
    }

    @Test
    @DisplayName("The ESP32 core includes the station-mode WiFi.h and its shim helpers without an access point")
    void shouldWireTheEsp32StationWifi() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ESP32);

        // When & Then
        assertThat(runtime.wifiIncludes(false)).isEqualTo("#include <WiFi.h>\n");
        assertThat(runtime.wifiIncludes(true)).isEqualTo("#include <WiFi.h>\n#include <WiFiUdp.h>\n");
        assertThat(runtime.udpDeclaration()).isEqualTo("static WiFiUDP juno_udp;");
        assertThat(runtime.wifiHelpers()).contains("juno_wifi_begin(", "juno_wifi_mac_address(")
                .doesNotContain("WiFi.beginAP");
    }

    @Test
    @DisplayName("The ESP32 core fills UUIDs from its hardware random-number generator")
    void shouldFillUuidsFromTheEsp32HardwareRandom() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ESP32);

        // When & Then
        assertThat(runtime.uuidRandomHelpers()).contains("esp_fill_random(target, length)", "return false;");
    }

    @Test
    @DisplayName("The classic AVR core uses the documented weak random UUID provider")
    void shouldUseWeakRandomUuidProviderOnClassicAvr() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.CLASSIC_AVR);

        // When & Then
        assertThat(runtime.uuidRandomHelpers()).contains("analogRead(A5)", "randomSeed(seed)", "micros()");
    }

    @Test
    @DisplayName("The ESP32 core names its own BLE adapter, while the UNO boards keep ArduinoBLE")
    void shouldNameTheEsp32BleAdapter() {
        // Then
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).bleNames())
                .isEqualTo(new CoreRuntime.BleNames("JunoBLEDevice", "JunoBLECharacteristic", "juno_ble"));
        assertThat(coreRuntimes.of(ArduinoCore.RENESAS_UNO).bleNames()).isEqualTo(CoreRuntime.BleNames.ARDUINO_BLE);
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).bleHelpers()).contains("class JunoBLEDevice");
    }

    private static Arguments esp32Feature(String feature, Consumer<CoreRuntime> use) {
        return arguments(feature, use);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unsupportedEsp32Features")
    @DisplayName("The ESP32 core rejects what it does not wire yet")
    void shouldRejectWhatTheEsp32CoreDoesNotWireYet(String feature, Consumer<CoreRuntime> use) {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ESP32);

        // When & Then
        assertThatThrownBy(() -> use.accept(runtime))
                .hasMessage("The Xtensa assembly backend (Nano ESP32) does not support this yet: " + feature
                        + " on the ESP32 core");
    }

    @Test
    @DisplayName("The ESP32 core calls the delays directly and the GPIO functions through pin-remap wrappers")
    void shouldReachTheEsp32GpioThroughPinRemapWrappers() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.ESP32);

        // When & Then
        assertThat(new String[] {runtime.delayMillisFunction(), runtime.delayMicrosFunction(),
                runtime.gpioFunction("pinMode"), runtime.gpioFunction("analogWrite"), runtime.gpioFunction("millis"),
                Integer.toString(runtime.builtinLedPin())})
                .containsExactly("delay", "delayMicroseconds", "juno_pin_mode", "juno_analog_write", "millis", "13");
    }

    @Test
    @DisplayName("Cores without pin remapping call the Arduino GPIO functions by name")
    void shouldCallTheGpioFunctionsByNameWithoutPinRemapping() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RENESAS_UNO);

        // When & Then
        assertThat(runtime.gpioFunction("digitalWrite")).isEqualTo("digitalWrite");
    }

    @Test
    @DisplayName("The Pico 2 W HTTPS client parses its CA bundle once and sets the clock before a TLS handshake")
    void shouldGiveThePicoHttpsClientParsedAnchorsAndAClock() {
        // Given
        CoreRuntime runtime = coreRuntimes.of(ArduinoCore.RP2350);

        // When
        String helpers = runtime.httpsHelpers(HttpsTrust.BOARD);

        // Then
        assertThat(runtime.tlsClockHelpers()).contains("static bool juno_pico_tls_clock()",
                        "NTP.waitSet(10000);", "juno_tls_accept_time(time(nullptr));",
                        "JUNO_TLS_ERROR_INVALID_TIME");
        assertThat(helpers).contains("juno_pico_anchors = new BearSSL::X509List(juno_pico_ca);",
                        "setTrustAnchors(juno_pico_anchors);",
                        "if (!juno_pico_tls_clock()) {")
                .doesNotContain("setTrustAnchors(&juno_pico_ca);");
        assertThat(runtime.smtpStarttlsTrust()).contains("juno_pico_smtp_ca",
                "if (!juno_pico_tls_clock()) return JUNO_TLS_ERROR_INVALID_TIME;", "client.setCACert(juno_pico_smtp_ca);");
    }

    @Test
    @DisplayName("The ESP32 TLS library takes its large buffers from PSRAM before the first handshake")
    void shouldKeepEsp32TlsBuffersOutOfInternalMemory() {
        assertThat(coreRuntimes.of(ArduinoCore.ESP32).tlsClockHelpers()).containsSubsequence(
                "large ? JUNO_TLS_EXTERNAL_CAPS : JUNO_TLS_INTERNAL_CAPS",
                "large ? JUNO_TLS_INTERNAL_CAPS : JUNO_TLS_EXTERNAL_CAPS",
                "mbedtls_platform_set_calloc_free(juno_esp_tls_calloc, heap_caps_free)",
                "static bool juno_esp_tls_clock() {", "juno_esp_tls_memory();", "juno_tls_accept_time(");
    }

    @Test
    @DisplayName("TLS clock helpers reject rollback and expose stable native error categories")
    void shouldHardenTlsClockAndExposeErrorCategories() {
        for (ArduinoCore core : new ArduinoCore[] {ArduinoCore.ESP32, ArduinoCore.RP2350}) {
            String helpers = coreRuntimes.of(core).tlsClockHelpers();

            assertThat(helpers).contains("juno_tls_accept_time(time(nullptr))", "juno_tls_time_lower_bound",
                    "JUNO_TLS_ERROR_INVALID_TIME", "juno_tls_last_error_code");
        }
        CoreRuntime portenta = coreRuntimes.of(ArduinoCore.MBED_PORTENTA);
        // The shared state comes with the clock helpers, emitted for every TLS program, not with the trust helpers,
        // which only an SSLContext or SPKI-pinning program links.
        assertThat(portenta.tlsClockHelpers())
                .contains("JUNO_TLS_ERROR_CERTIFICATE_EXPIRED", "JUNO_TLS_ERROR_CERTIFICATE_NOT_YET_VALID",
                        "JUNO_TLS_ERROR_UNTRUSTED_ROOT", "JUNO_TLS_ERROR_HANDSHAKE", "juno_tls_time_lower_bound",
                        "static bool juno_tls_accept_time(");
        assertThat(portenta.httpsTrustHelpers()).doesNotContain("static bool juno_tls_accept_time(");
        assertThat(portenta.httpsHelpers()).contains("juno_tls_accept_time(time(nullptr))");
    }

    @Test
    @DisplayName("A core without a verified STARTTLS trust setup fails closed")
    void shouldRejectUnauthenticatedStarttlsByDefault() {
        assertThat(coreRuntimes.of(ArduinoCore.RENESAS_UNO).smtpStarttlsTrust()).isEqualTo("return -13;");
    }

    private static Board boardOf(ArduinoCore core) {
        return java.util.Arrays.stream(Board.values()).filter(board -> board.core() == core).findFirst().orElseThrow();
    }

    private static ResolvedRuntimeConfig resolvedFor(ArduinoCore core) {
        return RuntimeConfig.DEFAULT.resolveFor(boardOf(core));
    }
}
