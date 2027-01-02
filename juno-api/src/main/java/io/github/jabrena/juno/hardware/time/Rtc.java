package io.github.jabrena.juno.hardware.time;

import java.time.LocalDateTime;

/**
 * The board's battery-backed real-time clock, which keeps the date and time while the board is off. Take it once from
 * {@code MCU.getRtc()}; each {@link #now()} reads the clock and returns a new {@link LocalDateTime}.
 *
 * @since 0.3.0
 */
public interface Rtc {
    /** The date and time the clock holds now, or {@link LocalDateTime#MIN} when the clock cannot be read. */
    LocalDateTime now();

    /**
     * Sets the clock to {@code dateTime}, for instance a {@link LocalDateTime#now()} synchronised over the network.
     *
     * @return whether the clock was set; {@code false} when the clock cannot hold the value (the Chain Captain's RX8130
     *     keeps years 2000 to 2099 only) or cannot be written
     */
    boolean set(LocalDateTime dateTime);
}
