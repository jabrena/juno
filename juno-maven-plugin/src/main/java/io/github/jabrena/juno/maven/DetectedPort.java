package io.github.jabrena.juno.maven;

import java.util.List;
import java.util.Set;

/**
 * A serial port {@code arduino-cli board list} reported, with the boards it recognized on it.
 *
 * @param protocol the port protocol, such as {@code serial}; blank when not reported
 * @since 0.1.0
 */
record DetectedPort(String address, String protocol, List<String> boardNames, List<String> fqbns, String vendorId) {
    /** Boards whose native USB reports only Espressif's vendor ID. */
    private static final Set<String> ESPRESSIF_USB_BOARDS = Set.of("m5stack:esp32:m5stack_cardputer",
            "m5stack:esp32:m5stack_chain_captain", "m5stack:esp32:m5stack_corep4x",
            "esp32:esp32:lilygo_t_display_s3");

    DetectedPort {
        boardNames = List.copyOf(boardNames);
        fqbns = List.copyOf(fqbns);
    }

    /**
     * Whether a board with {@code fqbn} is connected on this port. Some boards connect without an identity Arduino CLI
     * can match: the M5Stack boards and the LILYGO T-Display-S3, whose chip's native USB reports only Espressif's vendor
     * ID (Arduino CLI lists it as the generic {@code esp32:esp32:esp32_family}), and an arduino-pico board held in BOOTSEL,
     * which shows up as the core's {@code uf2conv} mass-storage port. Board menu options after the third segment (a
     * sketch built with {@code os=freertos}, say) do not change which board it is.
     */
    boolean hosts(String fqbn) {
        boolean espressifUsb = ESPRESSIF_USB_BOARDS.contains(boardOf(fqbn));
        boolean pico = fqbn.startsWith("rp2040:rp2040:");
        return fqbns.contains(fqbn) || fqbns.contains(boardOf(fqbn))
                || (espressifUsb && protocol.equals("serial") && vendorId.equalsIgnoreCase("0x303A"))
                || (pico && protocol.equals("uf2conv") && fqbns.isEmpty());
    }

    /** One line of {@code juno:boards} output. */
    String describe() {
        String protocolSuffix = protocol.isBlank() ? "" : " [" + protocol + "]";
        String boards = fqbns.isEmpty()
                ? "unknown board"
                : String.join(", ", boardNames) + " (" + String.join(", ", fqbns) + ")";
        return "  " + address + protocolSuffix + " - " + boards;
    }

    private static String boardOf(String fqbn) {
        String[] segments = fqbn.split(":", 4);
        return segments.length < 3 ? fqbn : segments[0] + ":" + segments[1] + ":" + segments[2];
    }
}
