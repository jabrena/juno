package io.github.jabrena.juno.hardware.device.grove.sensors;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.gps.NmeaGps;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * Reads the Seeed <a href="https://wiki.seeedstudio.com/Grove-GPS-Air530/">Grove GPS Air530</a>
 * over its one-way UART output. The module emits NMEA 0183 sentences at 9,600 baud by default;
 * connect its TX wire to the selected Grove signal pin, normally {@code D2} on a
 * {@link io.github.jabrena.juno.hardware.device.grove.GroveBaseShield}.
 *
 * <p>The reader uses a software UART, so it does not consume the board's USB serial console or
 * require an Arduino library; the sentences it reads are decoded by Juno's one NMEA parser, {@link NmeaGps}. The sentence and position arrays belong to the caller and every
 * operation is allocation-free after construction.
 *
 * @since 0.1.0
 */
public final class GroveGpsAir530 {
    public static final int DEFAULT_BAUD = 9_600;
    public static final int SENTENCE_CAPACITY = 96;
    public static final int POSITION_LENGTH = 5;
    public static final int LATITUDE_MICRODEGREES = 0;
    public static final int LONGITUDE_MICRODEGREES = 1;
    public static final int ALTITUDE_CENTIMETRES = 2;
    public static final int SATELLITES = 3;
    public static final int FIX_QUALITY = 4;

    private static final int BIT_MICROS = 1_000_000 / DEFAULT_BAUD;
    private static final int NO_DATA = -1;
    private static final int BAD_FRAME = -2;

    private final Gpio gpio;
    private final Clock clock;
    private final int receivePin;
    private final NmeaGps nmea = new NmeaGps();

    /** Creates a reader on the UNO's own GPIO and clock. */
    public GroveGpsAir530(int receivePin) {
        this(MCU.getGpio(), MCU.getClock(), receivePin);
    }

    /** Creates a reader whose GPIO and clock can be replaced by mocks in a unit test. */
    public GroveGpsAir530(Gpio gpio, Clock clock, int receivePin) {
        if (receivePin < 0) {
            throw new IllegalArgumentException("GPS receive pin must be non-negative");
        }
        this.gpio = gpio;
        this.clock = clock;
        this.receivePin = receivePin;
    }

    /** Configures the GPS TX pin as an idle-high software-UART input. Call once at startup. */
    public void begin() {
        gpio.pinMode(receivePin, gpio.getInputPullup());
    }

    /**
     * Reads the next complete NMEA sentence, without its line ending, into {@code sentence}.
     * Bytes before {@code '$'} are discarded so a call can start in the middle of the continuous
     * GPS stream.
     *
     * @param sentence caller-owned sentence buffer
     * @param sentenceLength writable capacity in {@code sentence}
     * @param timeoutMillis maximum time to wait for the next sentence start
     * @return sentence length, {@code 0} when no sentence started before the timeout, or {@code -1}
     *         when the sentence did not fit
     */
    public int readSentence(byte[] sentence, int sentenceLength, int timeoutMillis) {
        checkLength(sentence, sentenceLength, "sentenceLength");
        int timeout = timeoutMicros(timeoutMillis);
        int deadline = timeout == 0 ? 0 : clock.micros() + timeout;
        int value;
        do {
            value = readByteUntil(deadline);
            if (value == NO_DATA) {
                return 0;
            }
        } while (value != '$');

        int length = 1;
        sentence[0] = '$';
        boolean overflow = false;
        while (true) {
            value = readByteUntil(0);
            if (value < 0) {
                return value == NO_DATA ? 0 : -1;
            }
            if (value == '\n') {
                return overflow ? -1 : length;
            }
            if (value == '\r') {
                continue;
            }
            if (length < sentenceLength) {
                sentence[length++] = (byte) value;
            } else {
                overflow = true;
            }
        }
    }

    /**
     * Reads sentences until a checksum-valid GGA fix is received and writes its values to
     * {@code position}. Latitude and longitude are signed millionths of a degree, altitude is in
     * centimetres, and the last two entries contain the satellite count and NMEA fix quality.
     *
     * <p>The caller reuses both arrays between calls. The position is left unchanged when the
     * timeout expires or no valid fix was received.
     */
    public boolean readPosition(byte[] sentence, int sentenceLength, int[] position, int positionLength,
            int timeoutMillis) {
        checkLength(position, positionLength, "positionLength");
        int started = clock.millis();
        while (timeoutMillis <= 0 || clock.millis() - started < timeoutMillis) {
            int remaining = timeoutMillis <= 0 ? 0 : timeoutMillis - (clock.millis() - started);
            int length = readSentence(sentence, sentenceLength, remaining);
            if (length > 0 && parseGga(sentence, length, position, positionLength)) {
                return true;
            }
            if (timeoutMillis > 0 && clock.millis() - started >= timeoutMillis) {
                return false;
            }
        }
        return false;
    }

    /**
     * Decodes one checksum-valid GGA sentence into a caller-owned five-int position array, through the shared
     * {@link NmeaGps} parser that {@link #getGps()} returns. The array is left unchanged for any other sentence.
     */
    public boolean parseGga(byte[] sentence, int sentenceLength, int[] position, int positionLength) {
        checkLength(sentence, sentenceLength, "sentenceLength");
        checkLength(position, positionLength, "positionLength");
        if (!nmea.decode(sentence, sentenceLength) || !nmea.decodedFix()) {
            return false;
        }
        position[LATITUDE_MICRODEGREES] = nmea.latitudeMicrodegrees();
        position[LONGITUDE_MICRODEGREES] = nmea.longitudeMicrodegrees();
        position[ALTITUDE_CENTIMETRES] = nmea.altitudeCentimetres();
        position[SATELLITES] = nmea.satellitesUsed();
        position[FIX_QUALITY] = nmea.fixQuality();
        return true;
    }

    /**
     * The NMEA parser every sentence passed to {@link #parseGga} goes through: after {@link #readPosition} it also
     * holds the time, speed and satellites in view of any {@code RMC} and {@code GSV} sentences decoded.
     */
    public NmeaGps getGps() {
        return nmea;
    }

    private int readByteUntil(int deadline) {
        while (gpio.digitalRead(receivePin)) {
            if (deadline != 0 && clock.micros() - deadline >= 0) {
                return NO_DATA;
            }
        }
        Delay.micros(BIT_MICROS + BIT_MICROS / 2);
        int value = 0;
        for (int bit = 0; bit < 8; bit++) {
            if (gpio.digitalRead(receivePin)) {
                value |= 1 << bit;
            }
            Delay.micros(BIT_MICROS);
        }
        if (!gpio.digitalRead(receivePin)) {
            return BAD_FRAME;
        }
        return value;
    }

    private static int timeoutMicros(int timeoutMillis) {
        if (timeoutMillis <= 0) {
            return 0;
        }
        return timeoutMillis > Integer.MAX_VALUE / 1_000 ? Integer.MAX_VALUE : timeoutMillis * 1_000;
    }

    private static void checkLength(byte[] buffer, int length, String name) {
        if (length < 1 || length > buffer.length) {
            throw new IllegalArgumentException(name + " must be positive and fit its buffer");
        }
    }

    private static void checkLength(int[] buffer, int length, String name) {
        if (length < POSITION_LENGTH || length > buffer.length) {
            throw new IllegalArgumentException(name + " must be at least 5 and fit its buffer");
        }
    }
}
