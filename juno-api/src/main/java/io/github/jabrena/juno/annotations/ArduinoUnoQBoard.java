package io.github.jabrena.juno.annotations;

/**
 * Selects the Arduino UNO Q as {@link Board @Board}'s target: Juno programs run on its STM32U585
 * microcontroller (Cortex-M33) under Arduino's Zephyr core. Wi-Fi and Bluetooth belong to the board's
 * Linux side and are not available yet.
 *
 * @since 0.3.0
 */
public final class ArduinoUnoQBoard implements BoardSupported {
    private ArduinoUnoQBoard() {
    }
}
