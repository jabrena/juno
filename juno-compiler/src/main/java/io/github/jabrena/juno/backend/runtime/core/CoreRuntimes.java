package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.board.ArduinoCore;

/**
 * The one place that names a {@link CoreRuntime} implementation: each {@link ArduinoCore} maps to exactly one.
 *
 * @since 0.1.0
 */
public final class CoreRuntimes {

    public CoreRuntime of(ArduinoCore core) {
        return switch (core) {
            case CLASSIC_AVR -> new ClassicAvrCoreRuntime();
            case RENESAS_UNO -> new RenesasCoreRuntime();
            case ESP32 -> new Esp32CoreRuntime(ArduinoCore.ESP32);
            case ESP32_CAM -> new Esp32CoreRuntime(ArduinoCore.ESP32_CAM);
            case M5STACK_ESP32 -> new Esp32CoreRuntime(ArduinoCore.M5STACK_ESP32);
            case M5STACK_CHAIN_CAPTAIN -> new Esp32CoreRuntime(ArduinoCore.M5STACK_CHAIN_CAPTAIN);
            case M5STACK_ESP32_P4 -> new Esp32CoreRuntime(ArduinoCore.M5STACK_ESP32_P4);
            case ESP32_S3 -> new Esp32CoreRuntime(ArduinoCore.ESP32_S3);
            case RP2350 -> new Rp2350CoreRuntime();
            case MBED_PORTENTA -> new MbedPortentaCoreRuntime();
            case ZEPHYR -> new ZephyrCoreRuntime();
        };
    }
}
