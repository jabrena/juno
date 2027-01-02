package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.time.Rtc;

import java.time.LocalDateTime;

/**
 * The Chain Captain's RX8130 real-time clock, implemented by a compiler intrinsic over M5Unified's Rtc.
 *
 * @since 0.3.0
 */
public final class NativeRtc implements Rtc {
    private static final NativeRtc INSTANCE = new NativeRtc();
    private static Rtc rtc = INSTANCE;

    private NativeRtc() {
    }

    /** The clock the MCU facade hands out. */
    public static Rtc rtc() {
        return rtc;
    }

    /** Replaces the clock for a whole-program emulator or unit test, never on the board. */
    public static void setRtc(Rtc replacement) {
        rtc = replacement;
    }

    @Override
    public native LocalDateTime now();

    @Override
    public native boolean set(LocalDateTime dateTime);
}
