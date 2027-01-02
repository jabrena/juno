package io.github.jabrena.juno.board;

import java.util.Arrays;

/**
 * An Arduino CLI fully qualified board name: {@code vendor:architecture:board}, optionally followed by
 * {@code :option=value,option=value} board menu options. arduino-cli rejects a second {@code :} before more options,
 * so options are always added through {@link #withOptions}.
 *
 * @param value the FQBN as arduino-cli takes it
 * @since 0.3.0
 */
public record Fqbn(String value) {

    private static final int BOARD_PARTS = 3;

    /** The FQBN {@code value}. */
    public static Fqbn of(String value) {
        return new Fqbn(value);
    }

    /**
     * This FQBN with {@code options} added: board menu options each starting with a comma ({@code ",os=freertos"}),
     * or {@code ""} for none. They follow a {@code :} when this FQBN has no options yet, else a comma.
     */
    public Fqbn withOptions(String options) {
        if (options.isEmpty()) {
            return this;
        }
        if (!options.startsWith(",")) {
            throw new IllegalArgumentException("FQBN options must start with a comma: " + options);
        }
        return new Fqbn(hasOptions() ? value + options : value + ":" + options.substring(1));
    }

    /** The {@code vendor:architecture:board} part, without menu options. */
    public String board() {
        String[] parts = value.split(":", BOARD_PARTS + 1);
        return String.join(":", Arrays.copyOf(parts, Math.min(parts.length, BOARD_PARTS)));
    }

    /** Whether this FQBN sets the menu option {@code option} ({@code "target_core=cm4"}). */
    public boolean hasOption(String option) {
        return hasOptions() && Arrays.asList(value.substring(board().length() + 1).split(",")).contains(option);
    }

    private boolean hasOptions() {
        return value.length() > board().length();
    }

    @Override
    public String toString() {
        return value;
    }
}
