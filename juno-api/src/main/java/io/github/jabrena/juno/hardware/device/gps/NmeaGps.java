package io.github.jabrena.juno.hardware.device.gps;

import io.github.jabrena.juno.hardware.serial.Uart;

/**
 * A GPS receiver that streams NMEA 0183 sentences over a hardware serial port, such as the ATGM336H on M5Stack's Cap
 * LoRa-1262 or any u-blox, Quectel or AT6558/AT6668 module. {@link #poll()} never waits: it drains the bytes the
 * port holds, checks each sentence's checksum and keeps the latest of three kinds, from any constellation (GPS, GLONASS,
 * Galileo, BeiDou or a combined {@code GN} talker):
 *
 * <ul>
 *   <li>{@code GGA}: fix quality, position, altitude, satellites used and horizontal dilution of precision;</li>
 *   <li>{@code RMC}: UTC time and date, speed over ground and course;</li>
 *   <li>{@code GSV}: every satellite in view with its elevation, azimuth and signal-to-noise ratio, for a sky
 *       plot. A satellite missing from three consecutive {@code RMC} epochs is dropped.</li>
 * </ul>
 *
 * <p>A receiver read some other way, such as {@code GroveGpsAir530}'s software UART, feeds whole sentences to
 * {@link #decode(byte[], int)} of a parser made with {@link #NmeaGps()}: this class is Juno's one NMEA parser.
 *
 * <p>Position is in signed millionths of a degree (north and east positive), altitude in centimetres above mean sea
 * level. Create it once, at startup: it allocates its sentence buffer and satellite table then and nothing
 * afterwards; call {@link #poll()} often enough that the port's receive buffer does not overflow (at 115200 baud a
 * 256-byte buffer fills in about 20 ms of continuous output, though receivers send a burst once a second).
 *
 * @since 0.3.0
 */
@SuppressWarnings({"PMD.GodClass", "PMD.TooManyFields", "PMD.CyclomaticComplexity"})
public final class NmeaGps {
    /** The most satellites {@link #satellitesInView()} reports at once. */
    public static final int MAX_SATELLITES = 48;
    /** A GPS (Navstar) satellite: {@link #satelliteSystem(int)}. */
    public static final int SYSTEM_GPS = 0;
    /** A GLONASS satellite. */
    public static final int SYSTEM_GLONASS = 1;
    /** A Galileo satellite. */
    public static final int SYSTEM_GALILEO = 2;
    /** A BeiDou satellite. */
    public static final int SYSTEM_BEIDOU = 3;
    /** A QZSS satellite. */
    public static final int SYSTEM_QZSS = 4;
    /** A satellite reported under another talker. */
    public static final int SYSTEM_OTHER = 5;

    private static final int LINE_CAPACITY = 100;
    private static final int MAX_FIELDS = 24;
    private static final int STALE_EPOCHS = 3;
    private static final int NO_VALUE = Integer.MIN_VALUE;

    /** The port of a parser fed only through {@link #decode(byte[], int)}: nothing ever arrives. */
    private static final Uart NO_PORT = new SilentUart();

    private final Uart uart;
    private final byte[] line = new byte[LINE_CAPACITY];
    private final int[] fieldStarts = new int[MAX_FIELDS];
    private final int[] satSystem = new int[MAX_SATELLITES];
    private final int[] satPrn = new int[MAX_SATELLITES];
    private final int[] satElevation = new int[MAX_SATELLITES];
    private final int[] satAzimuth = new int[MAX_SATELLITES];
    private final int[] satSnr = new int[MAX_SATELLITES];
    private final int[] satEpoch = new int[MAX_SATELLITES];
    private int satCount;
    private int epoch;

    private int lineLength;
    private boolean inSentence;
    private boolean overflow;
    private int fieldCount;
    private int checksumStart;

    private int sentences;
    private int fixQuality;
    private int satellitesUsed;
    private int hdopHundredths;
    private int latitude;
    private int longitude;
    private int altitude;
    private boolean positionKnown;
    private boolean decodedFix;
    private boolean timeKnown;
    private boolean dateKnown;
    private int hours;
    private int minutes;
    private int seconds;
    private int day;
    private int month;
    private int year;
    private int speedKnotsHundredths;
    private int courseHundredths;

    /** The receiver on {@code uart}. Call {@link #begin(int)} next. */
    public NmeaGps(Uart uart) {
        this.uart = uart;
    }

    /** A parser with no port of its own, fed whole sentences through {@link #decode(byte[], int)}. */
    public NmeaGps() {
        this(NO_PORT);
    }

    /** Opens the port at the receiver's {@code baud}: 9600 for most modules, 115200 for the AT6668. */
    public void begin(int baud) {
        uart.begin(baud);
    }

    /**
     * Reads every byte the port holds and decodes each complete sentence; returns how many checksum-valid sentences
     * it decoded, 0 when none completed. Allocation-free.
     */
    public int poll() {
        int decoded = 0;
        while (uart.available() > 0) {
            int value = uart.read();
            if (value < 0) {
                break;
            }
            if (value == '$') {
                inSentence = true;
                overflow = false;
                line[0] = '$';
                lineLength = 1;
            } else if (!inSentence) {
                continue;
            } else if (value == '\r' || value == '\n') {
                inSentence = false;
                if (!overflow && decode()) {
                    decoded++;
                }
            } else if (lineLength < LINE_CAPACITY) {
                line[lineLength++] = (byte) value;
            } else {
                overflow = true;
            }
        }
        return decoded;
    }

    /** How many checksum-valid sentences {@link #poll()} has decoded since startup: proof the receiver is talking. */
    public int sentenceCount() {
        return sentences;
    }

    /**
     * Whether the last {@code GGA} reported a position fix with every field well formed: position, hemispheres,
     * satellites and altitude.
     */
    public boolean hasFix() {
        return fixQuality > 0 && positionKnown;
    }

    /** Whether the sentence decoded last was a {@code GGA} carrying such a fix. */
    public boolean decodedFix() {
        return decodedFix;
    }

    /** The {@code GGA} fix quality: 0 none, 1 GPS, 2 differential, 4 RTK fixed, 5 RTK float, 6 dead reckoning. */
    public int fixQuality() {
        return fixQuality;
    }

    /** Latitude of the last fix, in millionths of a degree, north positive. */
    public int latitudeMicrodegrees() {
        return latitude;
    }

    /** Longitude of the last fix, in millionths of a degree, east positive. */
    public int longitudeMicrodegrees() {
        return longitude;
    }

    /** Altitude of the last fix above mean sea level, in centimetres. */
    public int altitudeCentimetres() {
        return altitude;
    }

    /** Satellites used in the last fix. */
    public int satellitesUsed() {
        return satellitesUsed;
    }

    /** Horizontal dilution of precision of the last fix, in hundredths: 100 is ideal, above 500 poor. */
    public int hdopHundredths() {
        return hdopHundredths;
    }

    /** Whether an {@code RMC} has carried the UTC time of day. */
    public boolean hasTime() {
        return timeKnown;
    }

    /** Whether an {@code RMC} has carried the UTC date. */
    public boolean hasDate() {
        return dateKnown;
    }

    /** UTC hours, 0 to 23. */
    public int utcHours() {
        return hours;
    }

    /** UTC minutes, 0 to 59. */
    public int utcMinutes() {
        return minutes;
    }

    /** UTC seconds, 0 to 59. */
    public int utcSeconds() {
        return seconds;
    }

    /** UTC day of the month, 1 to 31. */
    public int utcDay() {
        return day;
    }

    /** UTC month, 1 to 12. */
    public int utcMonth() {
        return month;
    }

    /** UTC year, such as 2026. */
    public int utcYear() {
        return year;
    }

    /** Speed over ground, in hundredths of a knot. */
    public int speedKnotsHundredths() {
        return speedKnotsHundredths;
    }

    /** Speed over ground, in tenths of a kilometre per hour. */
    public int speedKilometresPerHourTenths() {
        return (int) ((long) speedKnotsHundredths * 1_852L / 10_000L);
    }

    /** Course over ground, in hundredths of a degree clockwise from true north. */
    public int courseHundredths() {
        return courseHundredths;
    }

    /** Satellites in view across every constellation; index the {@code satellite*} accessors below it. */
    public int satellitesInView() {
        return satCount;
    }

    /** The constellation of satellite {@code index}: {@link #SYSTEM_GPS} to {@link #SYSTEM_OTHER}. */
    public int satelliteSystem(int index) {
        return satSystem[index];
    }

    /** The PRN (satellite number) of satellite {@code index} within its constellation. */
    public int satellitePrn(int index) {
        return satPrn[index];
    }

    /** The elevation of satellite {@code index} above the horizon, 0 to 90 degrees; -1 when not reported. */
    public int satelliteElevation(int index) {
        return satElevation[index];
    }

    /** The azimuth of satellite {@code index}, 0 to 359 degrees clockwise from north; -1 when not reported. */
    public int satelliteAzimuth(int index) {
        return satAzimuth[index];
    }

    /** The signal-to-noise ratio of satellite {@code index}, 0 to 99 dB-Hz; 0 when it is not being tracked. */
    public int satelliteSnr(int index) {
        return satSnr[index];
    }

    /**
     * Decodes the first {@code length} bytes of {@code sentence}, a whole sentence from {@code $} to its checksum
     * without the line ending, as if it had just arrived: for a test or a recorded log. Returns whether it was a
     * checksum-valid sentence of at most 100 bytes. Allocation-free.
     */
    public boolean decode(byte[] sentence, int length) {
        if (length < 0 || length > LINE_CAPACITY || length > sentence.length) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            line[i] = sentence[i];
        }
        lineLength = length;
        return decode();
    }

    private boolean decode() {
        decodedFix = false;
        if (!splitFields()) {
            return false;
        }
        sentences++;
        if (isType('G', 'G', 'A')) {
            decodeGga();
        } else if (isType('R', 'M', 'C')) {
            decodeRmc();
        } else if (isType('G', 'S', 'V')) {
            decodeGsv();
        }
        return true;
    }

    /** Checks the {@code *hh} checksum and records where each comma-separated field starts. */
    private boolean splitFields() {
        int star = lineLength - 3;
        if (lineLength < 9 || line[0] != '$' || line[star] != '*') {
            return false;
        }
        int expected = (hex(line[star + 1]) << 4) | hex(line[star + 2]);
        if (expected < 0) {
            return false;
        }
        int actual = 0;
        for (int i = 1; i < star; i++) {
            actual ^= line[i] & 0xFF;
        }
        if (actual != expected) {
            return false;
        }
        checksumStart = star;
        fieldCount = 1;
        fieldStarts[0] = 1;
        for (int i = 1; i < star && fieldCount < MAX_FIELDS; i++) {
            if (line[i] == ',') {
                fieldStarts[fieldCount++] = i + 1;
            }
        }
        return true;
    }

    private boolean isType(char first, char second, char third) {
        return checksumStart >= 6 && line[3] == first && line[4] == second && line[5] == third
                && (checksumStart == 6 || line[6] == ',');
    }

    private void decodeGga() {
        fixQuality = Math.max(0, integer(6));
        int satellites = integer(7);
        satellitesUsed = Math.max(0, satellites);
        int hdop = decimal(8, 100);
        hdopHundredths = hdop == NO_VALUE ? 0 : hdop;
        int lat = coordinate(2, 3, 'N', 'S');
        int lon = coordinate(4, 5, 'E', 'W');
        int alt = decimal(9, 100);
        positionKnown = fixQuality > 0 && satellites >= 0 && lat != NO_VALUE && lon != NO_VALUE && alt != NO_VALUE;
        if (positionKnown) {
            latitude = lat;
            longitude = lon;
            altitude = alt;
        }
        decodedFix = positionKnown;
    }

    private void decodeRmc() {
        epoch++;
        dropStaleSatellites();
        int time = fieldStart(1);
        if (fieldLength(1) >= 6 && digits(time, 6)) {
            hours = twoDigits(time);
            minutes = twoDigits(time + 2);
            seconds = twoDigits(time + 4);
            timeKnown = true;
        }
        int date = fieldStart(9);
        if (fieldLength(9) == 6 && digits(date, 6)) {
            day = twoDigits(date);
            month = twoDigits(date + 2);
            year = 2000 + twoDigits(date + 4);
            dateKnown = true;
        }
        int speed = decimal(7, 100);
        speedKnotsHundredths = speed == NO_VALUE ? 0 : speed;
        int course = decimal(8, 100);
        courseHundredths = course == NO_VALUE ? 0 : course;
    }

    private void decodeGsv() {
        int system = system(line[1], line[2]);
        for (int group = 4; group + 2 < fieldCount; group += 4) {
            int prn = integer(group);
            if (prn <= 0) {
                continue;
            }
            int slot = satelliteSlot(system, prn);
            if (slot < 0) {
                return;
            }
            satElevation[slot] = integer(group + 1);
            satAzimuth[slot] = integer(group + 2);
            satSnr[slot] = Math.max(0, integer(group + 3));
            satEpoch[slot] = epoch;
        }
    }

    private int satelliteSlot(int system, int prn) {
        for (int i = 0; i < satCount; i++) {
            if (satSystem[i] == system && satPrn[i] == prn) {
                return i;
            }
        }
        if (satCount == MAX_SATELLITES) {
            return -1;
        }
        satSystem[satCount] = system;
        satPrn[satCount] = prn;
        return satCount++;
    }

    private void dropStaleSatellites() {
        int kept = 0;
        for (int i = 0; i < satCount; i++) {
            if (epoch - satEpoch[i] <= STALE_EPOCHS) {
                satSystem[kept] = satSystem[i];
                satPrn[kept] = satPrn[i];
                satElevation[kept] = satElevation[i];
                satAzimuth[kept] = satAzimuth[i];
                satSnr[kept] = satSnr[i];
                satEpoch[kept] = satEpoch[i];
                kept++;
            }
        }
        satCount = kept;
    }

    private static int system(byte first, byte second) {
        if (first == 'G' && second == 'P') {
            return SYSTEM_GPS;
        }
        if (first == 'G' && second == 'L') {
            return SYSTEM_GLONASS;
        }
        if (first == 'G' && second == 'A') {
            return SYSTEM_GALILEO;
        }
        if ((first == 'G' && second == 'B') || (first == 'B' && second == 'D')) {
            return SYSTEM_BEIDOU;
        }
        if ((first == 'G' && second == 'Q') || (first == 'Q' && second == 'Z')) {
            return SYSTEM_QZSS;
        }
        return SYSTEM_OTHER;
    }

    private int fieldStart(int field) {
        return field < fieldCount ? fieldStarts[field] : checksumStart;
    }

    private int fieldEnd(int field) {
        return field + 1 < fieldCount ? fieldStarts[field + 1] - 1 : checksumStart;
    }

    private int fieldLength(int field) {
        return field < fieldCount ? fieldEnd(field) - fieldStart(field) : 0;
    }

    /** Field {@code field} as a non-negative integer, or -1 when it is empty, missing or not a number. */
    private int integer(int field) {
        int length = fieldLength(field);
        if (length == 0 || length > 9) {
            return -1;
        }
        int start = fieldStart(field);
        int value = 0;
        for (int i = start; i < start + length; i++) {
            int digit = line[i] - '0';
            if (digit < 0 || digit > 9) {
                return -1;
            }
            value = value * 10 + digit;
        }
        return value;
    }

    /** Field {@code field}, a signed decimal, times {@code scale}; {@link #NO_VALUE} when empty or malformed. */
    private int decimal(int field, int scale) {
        if (fieldLength(field) == 0) {
            return NO_VALUE;
        }
        return scaled(fieldStart(field), fieldEnd(field), scale);
    }

    private int scaled(int start, int end, int scale) {
        boolean negative = start < end && line[start] == '-';
        int index = negative ? start + 1 : start;
        long whole = 0;
        boolean anyDigit = false;
        while (index < end && line[index] != '.') {
            int digit = line[index] - '0';
            if (digit < 0 || digit > 9 || whole > 100_000_000L) {
                return NO_VALUE;
            }
            whole = whole * 10 + digit;
            anyDigit = true;
            index++;
        }
        long result = whole * scale;
        if (index < end) {
            index++;
            for (int place = scale / 10; index < end; index++, place /= 10) {
                int digit = line[index] - '0';
                if (digit < 0 || digit > 9) {
                    return NO_VALUE;
                }
                result += (long) digit * place;
                anyDigit = true;
            }
        }
        if (!anyDigit || result > Integer.MAX_VALUE) {
            return NO_VALUE;
        }
        return negative ? (int) -result : (int) result;
    }

    /** A {@code [d]ddmm.mmmm} field and its hemisphere field as signed microdegrees; {@link #NO_VALUE} if invalid. */
    private int coordinate(int field, int hemisphereField, char positiveHemisphere, char negativeHemisphere) {
        int start = fieldStart(field);
        int end = fieldEnd(field);
        if (fieldLength(field) == 0 || fieldLength(hemisphereField) != 1) {
            return NO_VALUE;
        }
        byte hemisphere = line[fieldStart(hemisphereField)];
        if (hemisphere != positiveHemisphere && hemisphere != negativeHemisphere) {
            return NO_VALUE;
        }
        int dot = start;
        while (dot < end && line[dot] != '.') {
            dot++;
        }
        int degreeDigits = dot - start - 2;
        if (degreeDigits < 1 || degreeDigits > 3 || !digits(start, degreeDigits)) {
            return NO_VALUE;
        }
        int degrees = 0;
        for (int i = start; i < start + degreeDigits; i++) {
            degrees = degrees * 10 + (line[i] - '0');
        }
        int minuteMillionths = scaled(start + degreeDigits, end, 1_000_000);
        if (minuteMillionths == NO_VALUE || minuteMillionths >= 60_000_000) {
            return NO_VALUE;
        }
        int value = degrees * 1_000_000 + (minuteMillionths + 30) / 60;
        return hemisphere == negativeHemisphere ? -value : value;
    }

    private boolean digits(int start, int count) {
        for (int i = start; i < start + count; i++) {
            if (line[i] < '0' || line[i] > '9') {
                return false;
            }
        }
        return true;
    }

    private int twoDigits(int start) {
        return (line[start] - '0') * 10 + (line[start + 1] - '0');
    }

    private static int hex(byte value) {
        if (value >= '0' && value <= '9') {
            return value - '0';
        }
        if (value >= 'A' && value <= 'F') {
            return value - 'A' + 10;
        }
        if (value >= 'a' && value <= 'f') {
            return value - 'a' + 10;
        }
        return -1;
    }

    /** The port of a parser with none: nothing arrives and nothing is sent. */
    private static final class SilentUart implements Uart {
        @Override
        public void begin(int baud) {
        }

        @Override
        public int available() {
            return 0;
        }

        @Override
        public int read() {
            return -1;
        }

        @Override
        public void write(int value) {
        }

        @Override
        public int write(byte[] data, int length) {
            return 0;
        }
    }
}
