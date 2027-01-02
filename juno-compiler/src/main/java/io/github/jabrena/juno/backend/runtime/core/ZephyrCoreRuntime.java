package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.runtime.ParallelBusRuntime;
import io.github.jabrena.juno.backend.runtime.RuntimeSource;
import io.github.jabrena.juno.backend.runtime.ShimLibraries;
import io.github.jabrena.juno.backend.runtime.ThreadRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.HttpsTrust;
import io.github.jabrena.juno.backend.runtime.spi.WatchdogRuntime;

/**
 * The UNO Q's {@code arduino:zephyr} core: it provides {@code yield()} itself but inlines
 * {@code delay()}/{@code delayMicroseconds()}, so they are reached through shim wrappers.
 *
 * @since 0.3.0
 */
final class ZephyrCoreRuntime implements CoreRuntime {
    private final RuntimeSource runtimeSource = new RuntimeSource();
    private final ParallelBusRuntime parallelBusRuntime = new ParallelBusRuntime();
    private final ThreadRuntime threadRuntime = new ThreadRuntime();
    private final ShimLibraries shimLibraries = new ShimLibraries();

    @Override
    public String delayMillisFunction() {
        return "juno_delay";
    }

    @Override
    public String rebootStatement() {
        return "NVIC_SystemReset();";
    }

    @Override
    public String delayMicrosFunction() {
        return "juno_delay_microseconds";
    }

    /**
     * PH10, {@code LED3}'s red channel — the first entry of the UNO Q board overlay's
     * {@code builtin-led-gpios} and the pin {@code LED_BUILTIN} resolves to in the Zephyr core; D13
     * on this board's header has no LED wired to it. Position within {@code digital-pin-gpios} in
     * {@code arduino_uno_q_stm32u585xx.overlay}, hardware-confirmed 2026-09-30.
     */
    @Override
    public int builtinLedPin() {
        return 50;
    }

    /** {@code Arduino_LED_Matrix.h} of the zephyr core declares {@code Arduino_LED_Matrix}, 13x8. */
    @Override
    public String ledMatrixType() {
        return "Arduino_LED_Matrix";
    }

    @Override
    public int ledMatrixColumns() {
        return 13;
    }

    /**
     * The same devicetree pin table the core's {@code digitalWrite} indexes, written through the GPIO driver's
     * raw port API: one call sets and clears any of a port's bits.
     */
    @Override
    public String parallelBusHelpers() {
        return parallelBusRuntime.helpers("""
                #include <zephyr/drivers/gpio.h>
                static const struct gpio_dt_spec juno_bus_pin_table[] = {
                    DT_FOREACH_PROP_ELEM_SEP(DT_PATH(zephyr_user), digital_pin_gpios, GPIO_DT_SPEC_GET_BY_IDX, (, ))};""",
                "const struct device*",
                """
                port = juno_bus_pin_table[pin].port;
                  mask = 1u << juno_bus_pin_table[pin].pin;""",
                "gpio_port_set_clr_bits_raw(port, set, clear);");
    }

    @Override
    public String wifiIncludes(boolean udp) {
        return runtimeSource.load("zephyr/bridge.cpp");
    }

    /** SdFat on the core's default hardware SPI bus, with D10 restored as the caller-controlled chip select. */
    @Override
    public String sdHelpers(int openFiles, int entries, int keyBytes, int valueBytes, int lineBytes) {
        return shimLibraries.sdHelpers(openFiles, entries, keyBytes, valueBytes, lineBytes, "",
                "(SPI.begin(), pinMode(chipSelectPin, OUTPUT), digitalWrite(chipSelectPin, HIGH), "
                        + "juno_sd.begin(SdSpiConfig(chipSelectPin, SHARED_SPI | USER_SPI_BEGIN, "
                        + "SD_SCK_MHZ(25), &SPI)))");
    }

    /**
     * ArduinoBLE goes through the bridge too. The radio's packets come one round trip through Linux at a time, slower
     * than a busy room's repeated advertisements arrive, and ArduinoBLE polls until none waits: the controller has to
     * leave the repeated ones out.
     */
    @Override
    public boolean bleScansWithDuplicates() {
        return false;
    }

    @Override
    public String bleHidHostIncludes() {
        return runtimeSource.load("zephyr/bridge.cpp");
    }

    @Override
    public String bleHidHostHelpers() {
        return runtimeSource.load("zephyr/ble-hid-host.cpp");
    }

    @Override
    public String wifiHelpers() {
        return runtimeSource.load("zephyr/wifi.cpp");
    }

    @Override
    public String tcpClientHelpers() {
        return runtimeSource.load("zephyr/tcp.cpp");
    }

    @Override
    public String flashHelpers() {
        return runtimeSource.load("zephyr/flash.cpp");
    }

    @Override
    public String uuidRandomHelpers() {
        return runtimeSource.load("zephyr/uuid-random.cpp");
    }

    @Override
    public String httpServerTransport() {
        return tcpClientHelpers() + runtimeSource.load("zephyr/http-server-listener.cpp")
                + runtimeSource.load("zephyr/http-server-transport.cpp");
    }

    /** The listener on Linux carries the bytes, and BearSSL ends the TLS session on the MCU. */
    @Override
    public String httpsServerTransport() {
        return tcpClientHelpers() + "#define JUNO_HTTP_ACCEPTOR_STACK_BYTES 8192\n"
                + runtimeSource.load("zephyr/http-server-listener.cpp")
                + runtimeSource.load("zephyr/https-server-transport.cpp");
    }

    /** A program's socket, which a Zephyr thread serves: a call of the bridge would hold every Juno thread. */
    @Override
    public String udpDeclaration() {
        return runtimeSource.load("zephyr/udp.cpp") + runtimeSource.load("zephyr/udp-background.cpp")
                + "static JunoBackgroundUdp juno_udp(JUNO_KEPT_UDP);";
    }

    @Override
    public String sntpUdpDeclaration() {
        return runtimeSource.load("zephyr/udp.cpp") + "static JunoBridgeUdp juno_sntp_udp(JUNO_KEPT_SNTP);";
    }

    @Override
    public String httpClientHelpers() {
        return tcpClientHelpers() + runtimeSource.load("zephyr/http-client.cpp");
    }

    @Override
    public String httpClientType() {
        return "JunoBridgeHttpClient";
    }

    /** The bridge's header, which every networked program has, declares the HTTPS client's transport too. */
    @Override
    public String httpsInclude() {
        return "";
    }

    @Override
    public String tlsClockHelpers() {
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
                static bool juno_http_prepare(JunoBridgeHttpsClient& client) {
                  client.setCACert(juno_runtime_trusted_ca);
                  return true;
                }
                """;
    }

    /** Linux does the handshake and does not show the server's key, so pins are refused. */
    @Override
    public String httpsTrustHelpers() {
        return runtimeSource.load("common/https-trust.cpp") + runtimeSource.load("zephyr/https-trust.cpp");
    }

    @Override
    public String httpsClientDeclaration() {
        return "JunoBridgeHttpsClient client;";
    }

    /** The delay wrappers, and the start-up clean-up every program needs, which has no hook of its own. */
    @Override
    public String yieldFunction() {
        return runtimeSource.load("zephyr/yield.cpp") + runtimeSource.load("zephyr/startup.cpp");
    }

    @Override
    public WatchdogRuntime watchdog(int timeoutMillis) {
        throw new UnsupportedOperationException("the Zephyr firmware does not enable its watchdog subsystem");
    }

    @Override
    public String threadIncludes() {
        return "#include <zephyr/kernel.h>\n";
    }

    @Override
    public String threadPort(ResolvedRuntimeConfig config) {
        return threadRuntime.zephyrPort(config.threadStackBytes());
    }
}
