package io.github.jabrena.juno.annotations;

/**
 * Selects the M5Stack CoreP4X as {@link Board @Board}'s target: an ESP32-P4, whose two cores are RISC-V. The board
 * has no radio, so programs that use Wi-Fi or Bluetooth are rejected at compile time.
 *
 * @since 0.3.0
 */
public final class M5StackCoreP4xBoard implements BoardSupported {
    private M5StackCoreP4xBoard() {
    }
}
