package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.runtime.ParallelBusRuntime;
import io.github.jabrena.juno.backend.runtime.RuntimeSource;
import io.github.jabrena.juno.backend.runtime.ShimLibraries;
import io.github.jabrena.juno.backend.runtime.ThreadRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.backend.runtime.spi.WatchdogRuntime;

import java.util.List;

/**
 * The UNO R4's {@code arduino:renesas_uno} core: {@code delay()}/{@code delayMicroseconds()} are real
 * symbols the assembly calls directly, and the shim overrides the core's weak {@code yield()} to keep
 * USB serviced.
 *
 * @since 0.1.0
 */
class RenesasCoreRuntime implements CoreRuntime {
    private final RuntimeSource runtimeSource = new RuntimeSource();
    private final ParallelBusRuntime parallelBusRuntime = new ParallelBusRuntime();
    private final ThreadRuntime threadRuntime = new ThreadRuntime();
    private final ShimLibraries shimLibraries = new ShimLibraries();


    /**
     * {@code Serial} is the USB console. {@code Serial1} is D0/D1, the Grove Base Shield's UART socket.
     */
    @Override
    public List<String> uartPorts() {
        return List.of("", "Serial1");
    }

    @Override
    public String delayMillisFunction() {
        return "delay";
    }

    @Override
    public String rebootStatement() {
        return "NVIC_SystemReset();";
    }

    @Override
    public String delayMicrosFunction() {
        return "delayMicroseconds";
    }

    @Override
    public int builtinLedPin() {
        return 13;
    }

    /** {@code Arduino_LED_Matrix.h} of the renesas_uno core declares {@code ArduinoLEDMatrix}, 12x8. */
    @Override
    public String ledMatrixType() {
        return "ArduinoLEDMatrix";
    }

    @Override
    public int ledMatrixColumns() {
        return 12;
    }

    /**
     * A pin's {@code g_pin_cfg} entry holds its RA port (high byte) and bit (low byte); each port's {@code PCNTR3}
     * sets its low half's bits and resets its high half's in one store.
     */
    @Override
    public String parallelBusHelpers() {
        return parallelBusRuntime.helpers("",
                "R_PORT0_Type*",
                """
                uint32_t io = static_cast<uint32_t>(g_pin_cfg[pin].pin);
                  port = reinterpret_cast<R_PORT0_Type*>(R_PORT0_BASE + (R_PORT1_BASE - R_PORT0_BASE) * (io >> 8));
                  mask = 1u << (io & 0xFFu);""",
                "port->PCNTR3 = (clear << 16) | set;");
    }

    @Override
    public String wifiIncludes(boolean udp) {
        // WiFiS3.h exposes WiFi, WiFiClient, WiFiServer, WiFiSSLClient and WiFiUDP.
        return "#include <WiFiS3.h>\n";
    }

    /** SdFat on the core's default hardware SPI bus. */
    @Override
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes);
    }

    @Override
    public String wifiHelpers() {
        // WiFiS3 serves one mode at a time and begin() already left access-point mode, so only an access point still
        // up is ended; WiFi.end() would also drop a station connection.
        return shimLibraries.wifiHelpers(ShimLibraries.AccessPointCalls.endedBy(
                "if (WiFi.status() == WL_AP_LISTENING || WiFi.status() == WL_AP_CONNECTED) WiFi.end();"));
    }

    /** The UNO R4 WiFi's ESP32-S3 keeps the NVS, reached by the core's Preferences library over the modem link. */
    @Override
    public boolean hasNvs() {
        return true;
    }

    @Override
    public String nvsHelpers() {
        return runtimeSource.load("common/nvs.cpp");
    }

    @Override
    public String flashHelpers() {
        return runtimeSource.load("renesas/flash.cpp");
    }

    @Override
    public String uuidRandomHelpers() {
        return runtimeSource.load("renesas/uuid-random.cpp");
    }

    @Override
    public String httpServerTransport() {
        return runtimeSource.load("renesas/http-server-transport.cpp");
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
        return "#include <WiFiSSLClient.h>\n";
    }

    @Override
    public String tlsClockHelpers() {
        // The shared TLS state stores time_t values; WiFiS3's headers do not pull in <time.h> themselves.
        return "#include <time.h>\n" + runtimeSource.load("common/tls-state.cpp");
    }

    @Override
    public String httpsHelpers() {
        return "";
    }

    @Override
    public String httpsHelpers(HttpsTrust trust) {
        if (!trust.usesProgramTrust()) {
            return httpsHelpers();
        }
        return """
                static bool juno_http_prepare(WiFiSSLClient& client) {
                  // Ask the WiFiS3 coprocessor for network time before its TLS handshake validates certificate dates.
                  WiFi.getTime();
                  client.setCACert(juno_runtime_trusted_ca);
                  return true;
                }
                """;
    }

    @Override
    public String httpsTrustHelpers() {
        return runtimeSource.load("common/https-trust.cpp") + """
                static const char* juno_runtime_trusted_ca = nullptr;

                // A null certificate restores WiFiS3's bundled root certificates.
                extern "C" int32_t juno_http_set_trusted_certificate(const uint8_t* certificate, int32_t length) {
                  if (certificate == nullptr) {
                    juno_runtime_trusted_ca = nullptr;
                    juno_tls_set_error(JUNO_TLS_OK);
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
    public String httpsClientDeclaration() {
        return "WiFiSSLClient client;";
    }

    @Override
    public String yieldFunction() {
        return runtimeSource.load("renesas/yield.cpp");
    }

    @Override
    public WatchdogRuntime watchdog(int timeoutMillis) {
        return new WatchdogRuntime("#include <WDT.h>\n", "WDT.begin(" + timeoutMillis + "u);", "WDT.refresh();",
                timeoutMillis);
    }

    @Override
    public String threadIncludes() {
        return "";
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config) {
        return threadRuntime.renesasPort(
                config.threadStackBytes());
    }
}
