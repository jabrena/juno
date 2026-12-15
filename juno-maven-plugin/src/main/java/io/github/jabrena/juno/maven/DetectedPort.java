package io.github.jabrena.juno.maven;

import java.util.List;

/**
 * A serial port {@code arduino-cli board list} reported, with the boards it recognized on it.
 *
 * @param protocol the port protocol, such as {@code serial}; blank when not reported
 */
record DetectedPort(String address, String protocol, List<String> boardNames, List<String> fqbns, String vendorId) {
    DetectedPort {
        boardNames = List.copyOf(boardNames);
        fqbns = List.copyOf(fqbns);
    }

    /**
     * Whether a board with {@code fqbn} is connected on this port. Three boards connect without an identity Arduino CLI
     * can match: the Cardputer and the LILYGO T-Display-S3, whose ESP32-S3 native USB reports only Espressif's vendor
     * ID (Arduino CLI lists it as the generic {@code esp32:esp32:esp32_family}), and an arduino-pico board held in BOOTSEL,
     * which shows up as the core's {@code uf2conv} mass-storage port. Board menu options after the third segment (a
     * sketch built with {@code os=freertos}, say) do not change which board it is.
     */
    boolean hosts(String fqbn) {
        boolean m5NativeUsb = fqbn.equals("m5stack:esp32:m5stack_cardputer")
                || fqbn.startsWith("m5stack:esp32:m5stack_cardputer:")
                || fqbn.equals("m5stack:esp32:m5stack_chain_captain")
                || fqbn.startsWith("m5stack:esp32:m5stack_chain_captain:");
        boolean tDisplayS3 = boardOf(fqbn).equals("esp32:esp32:lilygo_t_display_s3");
        boolean pico = fqbn.startsWith("rp2040:rp2040:");
        return fqbns.contains(fqbn) || fqbns.contains(boardOf(fqbn))
                || ((m5NativeUsb || tDisplayS3) && protocol.equals("serial") && vendorId.equalsIgnoreCase("0x303A"))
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
