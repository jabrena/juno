package io.github.jabrena.juno.api.hardware.device.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.gps.NmeaGps;
import io.github.jabrena.juno.hardware.device.lora.Sx1262Radio;
import io.github.jabrena.juno.hardware.device.m5stack.CapLora1262;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.keyboard.Keyboard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * A GPS sky radar and LoRa monitor for a Cardputer-Adv with a Cap LoRa-1262. The left half is a radar of the sky:
 * every satellite the GPS sees, by azimuth (north up) and elevation (the centre is straight overhead), coloured by
 * signal strength (grey not tracked, red weak, yellow fair, green strong), under a rotating sweep that makes each one
 * flare as it passes. The right panel shows the fix, position, altitude, speed and UTC time; below it, a scope of
 * the LoRa channel's signal strength and the last packet heard.
 *
 * <p>Every 30 seconds, or when Enter is pressed, the Cardputer broadcasts a {@code JUNO,<n>,<lat>,<lon>} beacon at
 * 868 MHz (spreading factor 9, 125 kHz: about 0.2 s on air, under the band's 1% duty cycle). A second Cardputer
 * running this program appears on the radar's rim at its bearing, with its distance in the panel. Status is also
 * logged over USB serial every two seconds. The program allocates its objects at startup and nothing in its loop.
 *
 * @since 0.3.0
 */
@Board(M5StackCardputerBoard.class)
@SuppressWarnings({"PMD.GodClass", "PMD.TooManyFields", "PMD.CyclomaticComplexity"})
public final class CapLora1262SkyRadar {
    private static final int FREQUENCY_KHZ = 868_000;
    private static final int BEACON_PERIOD_MILLIS = 30_000;
    private static final int FRAME_MILLIS = 80;
    private static final int PANEL_MILLIS = 500;
    private static final int LOG_MILLIS = 2_000;

    private static final int SKY_X = 67;
    private static final int SKY_Y = 67;
    private static final int SKY_RADIUS = 62;
    private static final int SWEEP_STEP_DEGREES = 8;
    private static final int TRAIL = 4;
    private static final int[] TRAIL_COLORS = {0x07E0, 0x0540, 0x0320, 0x01A0};
    private static final int GRID = 0x0260;
    private static final int GREY = 0x7BEF;
    private static final int ORANGE = 0xFD20;
    private static final int DIM = 0x4208;

    private static final int PANEL_X = 140;
    private static final int LINE = 10;
    private static final int SCOPE_X = 140;
    private static final int SCOPE_Y = 103;
    private static final int SCOPE_WIDTH = 98;
    private static final int SCOPE_HEIGHT = 30;
    private static final int RSSI_FLOOR = -125;
    private static final int RSSI_CEILING = -55;

    private static final int PAYLOAD_CAPACITY = 64;
    private static final int SHOWN_PAYLOAD = 16;
    private static final int MAX_SATELLITES = NmeaGps.MAX_SATELLITES;
    private static final double EARTH_RADIUS_METRES = 6_371_000.0;

    private final Display display;
    private final Keyboard keyboard;
    private final Clock clock;
    private final Sx1262Radio radio;
    private final NmeaGps gps;
    private final boolean radioReady;

    private final int[] trailAngles = new int[TRAIL];
    private final int[] shownX = new int[MAX_SATELLITES];
    private final int[] shownY = new int[MAX_SATELLITES];
    private int shownCount;
    private int sweep;

    private final byte[] received = new byte[PAYLOAD_CAPACITY];
    private final byte[] beacon = new byte[PAYLOAD_CAPACITY];
    private int receivedLength;
    private int sent;
    private int heard;
    private int beaconNumber;
    private int scopeColumn;

    private boolean peerKnown;
    private int peerLatitude;
    private int peerLongitude;
    private int peerDistanceMetres;
    private int peerBearing;
    private int shownPeerX = -1;
    private int shownPeerY = -1;

    private CapLora1262SkyRadar(Display display, Keyboard keyboard, Clock clock, CapLora1262 cap,
            boolean radioReady) {
        this.display = display;
        this.keyboard = keyboard;
        this.clock = clock;
        this.radio = cap.getRadio();
        this.gps = cap.getGps();
        this.radioReady = radioReady;
        for (int i = 0; i < TRAIL; i++) {
            trailAngles[i] = -1;
        }
    }

    /** Starts the Cap, shows what answered, then runs the radar. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        Display display = MCU.getDisplay();
        Keyboard keyboard = MCU.getKeyboard();
        Clock clock = MCU.getClock();

        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setTextColor(Display.GREEN, Display.BLACK);
        display.setCursor(30, 20);
        display.print("JUNO SKY RADAR");
        display.setTextSize(1);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(30, 50);
        display.print("Cap LoRa-1262 + GPS");

        CapLora1262 cap = new CapLora1262();
        boolean antenna = cap.begin();
        Sx1262Radio radio = cap.getRadio();
        boolean radioReady = radio.begin(FREQUENCY_KHZ);
        if (radioReady) {
            radio.startReceiving();
        }
        statusLine(display, 70, "Antenna switch", antenna);
        statusLine(display, 82, "SX1262 radio  ", radioReady);
        Serial.print("antenna=");
        Serial.println(antenna ? 1 : 0);
        Serial.print("radio=");
        Serial.println(radioReady ? 1 : 0);
        Delay.millis(2000);

        CapLora1262SkyRadar radar = new CapLora1262SkyRadar(display, keyboard, clock, cap, radioReady);
        radar.run();
    }

    private static void statusLine(Display display, int y, String label, boolean ok) {
        display.setCursor(30, y);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.print(label);
        display.setTextColor(ok ? Display.GREEN : Display.RED, Display.BLACK);
        display.print(ok ? " OK" : " FAIL");
    }

    private void run() {
        drawFrame();
        int now = clock.millis();
        int nextBeacon = now + 5_000;
        int nextFrame = now;
        int nextPanel = now;
        int nextLog = now + LOG_MILLIS;
        while (true) {
            gps.poll();
            keyboard.update();
            boolean beaconNow = keyboard.isChanged() && keyboard.isKeyPressed(Keyboard.ENTER);
            now = clock.millis();
            if (radioReady) {
                listen();
                if (beaconNow || now - nextBeacon >= 0) {
                    sendBeacon();
                    nextBeacon = clock.millis() + BEACON_PERIOD_MILLIS;
                    nextPanel = now;
                }
            }
            if (now - nextFrame >= 0) {
                drawSky();
                drawScope();
                nextFrame = now + FRAME_MILLIS;
            }
            if (now - nextPanel >= 0) {
                drawPanel();
                nextPanel = now + PANEL_MILLIS;
            }
            if (now - nextLog >= 0) {
                log();
                nextLog = now + LOG_MILLIS;
            }
            Delay.millis(2);
        }
    }

    private void listen() {
        int length = radio.receive(received);
        if (length < 0) {
            return;
        }
        receivedLength = length;
        heard++;
        readPeer();
        Serial.print("rx len=");
        Serial.print(length);
        Serial.print(" rssi=");
        Serial.print(radio.lastRssi());
        Serial.print(" snr=");
        Serial.println(radio.lastSnr());
    }

    private void sendBeacon() {
        int length = 0;
        length = appendText(beacon, length, "JUNO,");
        length = appendInt(beacon, length, beaconNumber++);
        beacon[length++] = ',';
        length = appendInt(beacon, length, gps.hasFix() ? gps.latitudeMicrodegrees() : 0);
        beacon[length++] = ',';
        length = appendInt(beacon, length, gps.hasFix() ? gps.longitudeMicrodegrees() : 0);
        if (radio.send(beacon, length)) {
            sent++;
        }
        radio.startReceiving();
        Serial.print("tx beacon=");
        Serial.print(beaconNumber - 1);
        Serial.print(" sent=");
        Serial.println(sent);
    }

    /** Reads a {@code JUNO,<n>,<lat>,<lon>} beacon from another Cardputer and works out where it is from here. */
    private void readPeer() {
        if (receivedLength < 5 || received[0] != 'J' || received[1] != 'U' || received[2] != 'N'
                || received[3] != 'O' || received[4] != ',') {
            return;
        }
        int field = skipField(5);
        int latitudeEnd = skipField(field);
        if (field < 0 || latitudeEnd < 0) {
            return;
        }
        int latitude = parseInt(field, latitudeEnd - 1);
        int longitude = parseInt(latitudeEnd, receivedLength);
        if (latitude == 0 && longitude == 0) {
            return;
        }
        peerLatitude = latitude;
        peerLongitude = longitude;
        peerKnown = true;
        locatePeer();
    }

    private void locatePeer() {
        if (!peerKnown || !gps.hasFix()) {
            return;
        }
        double toRadians = Math.PI / 180_000_000.0;
        double latitude = gps.latitudeMicrodegrees() * toRadians;
        double north = (peerLatitude - gps.latitudeMicrodegrees()) * toRadians;
        double east = (peerLongitude - gps.longitudeMicrodegrees()) * toRadians * Math.cos(latitude);
        peerDistanceMetres = (int) (Math.sqrt(north * north + east * east) * EARTH_RADIUS_METRES);
        int bearing = (int) (Math.atan2(east, north) * 180.0 / Math.PI);
        peerBearing = bearing < 0 ? bearing + 360 : bearing;
    }

    private void drawFrame() {
        display.fillScreen(Display.BLACK);
        display.drawVerticalLine(PANEL_X - 4, 0, 135, DIM);
        display.drawRect(SCOPE_X - 1, SCOPE_Y - 1, SCOPE_WIDTH + 2, SCOPE_HEIGHT + 2, DIM);
    }

    /** Erases what moved, then draws the grid, the sweep with its fading trail, the satellites and the peer. */
    private void drawSky() {
        int oldest = trailAngles[TRAIL - 1];
        if (oldest >= 0) {
            line(SKY_X, SKY_Y, rimX(oldest, SKY_RADIUS), rimY(oldest, SKY_RADIUS), Display.BLACK);
        }
        for (int i = 0; i < shownCount; i++) {
            display.fillCircle(shownX[i], shownY[i], 5, Display.BLACK);
        }
        if (shownPeerX >= 0) {
            display.fillCircle(shownPeerX, shownPeerY, 5, Display.BLACK);
        }
        for (int i = TRAIL - 1; i > 0; i--) {
            trailAngles[i] = trailAngles[i - 1];
        }
        sweep = (sweep + SWEEP_STEP_DEGREES) % 360;
        trailAngles[0] = sweep;

        drawGrid();
        for (int i = TRAIL - 1; i >= 0; i--) {
            if (trailAngles[i] >= 0) {
                line(SKY_X, SKY_Y, rimX(trailAngles[i], SKY_RADIUS), rimY(trailAngles[i], SKY_RADIUS),
                        TRAIL_COLORS[i]);
            }
        }
        drawSatellites();
        drawPeer();
    }

    private void drawGrid() {
        display.drawCircle(SKY_X, SKY_Y, SKY_RADIUS, GRID);
        display.drawCircle(SKY_X, SKY_Y, SKY_RADIUS * 2 / 3, GRID);
        display.drawCircle(SKY_X, SKY_Y, SKY_RADIUS / 3, GRID);
        display.drawHorizontalLine(SKY_X - SKY_RADIUS, SKY_Y, 2 * SKY_RADIUS + 1, GRID);
        display.drawVerticalLine(SKY_X, SKY_Y - SKY_RADIUS, 2 * SKY_RADIUS + 1, GRID);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(SKY_X - 2, 0);
        display.print('N');
        display.setCursor(SKY_X + SKY_RADIUS - 1, SKY_Y - 3);
        display.print('E');
        display.setCursor(SKY_X - 2, 127);
        display.print('S');
        display.setCursor(0, SKY_Y - 3);
        display.print('W');
    }

    private void drawSatellites() {
        int count = Math.min(gps.satellitesInView(), MAX_SATELLITES);
        for (int i = 0; i < count; i++) {
            int elevation = gps.satelliteElevation(i);
            int azimuth = gps.satelliteAzimuth(i);
            if (elevation < 0 || azimuth < 0) {
                shownX[i] = SKY_X;
                shownY[i] = SKY_Y;
                continue;
            }
            int radius = SKY_RADIUS * (90 - Math.min(90, elevation)) / 90;
            int x = rimX(azimuth, radius);
            int y = rimY(azimuth, radius);
            shownX[i] = x;
            shownY[i] = y;
            int behind = (sweep - azimuth + 360) % 360;
            boolean flare = behind < 3 * SWEEP_STEP_DEGREES && gps.satelliteSnr(i) > 0;
            display.fillCircle(x, y, flare ? 5 : 3, snrColor(gps.satelliteSnr(i)));
            if (flare) {
                display.drawCircle(x, y, 5, Display.WHITE);
            }
        }
        shownCount = count;
    }

    private void drawPeer() {
        shownPeerX = -1;
        if (!peerKnown || !gps.hasFix()) {
            return;
        }
        shownPeerX = rimX(peerBearing, SKY_RADIUS - 4);
        shownPeerY = rimY(peerBearing, SKY_RADIUS - 4);
        display.fillCircle(shownPeerX, shownPeerY, 4, Display.MAGENTA);
    }

    private static int snrColor(int snr) {
        if (snr <= 0) {
            return GREY;
        }
        if (snr < 20) {
            return Display.RED;
        }
        return snr < 30 ? Display.YELLOW : Display.GREEN;
    }

    /** One column of the channel-strength scope per frame, behind a white write head. */
    private void drawScope() {
        if (!radioReady) {
            return;
        }
        int rssi = Math.max(RSSI_FLOOR, Math.min(RSSI_CEILING, radio.currentRssi()));
        int height = (rssi - RSSI_FLOOR) * SCOPE_HEIGHT / (RSSI_CEILING - RSSI_FLOOR);
        int x = SCOPE_X + scopeColumn;
        display.drawVerticalLine(x, SCOPE_Y, SCOPE_HEIGHT, Display.BLACK);
        int color = rssi > -80 ? Display.RED : rssi > -100 ? Display.YELLOW : Display.CYAN;
        display.drawVerticalLine(x, SCOPE_Y + SCOPE_HEIGHT - height, Math.max(1, height), color);
        scopeColumn = (scopeColumn + 1) % SCOPE_WIDTH;
        display.drawVerticalLine(SCOPE_X + scopeColumn, SCOPE_Y, SCOPE_HEIGHT, Display.WHITE);
    }

    private void drawPanel() {
        display.setTextSize(1);
        int y = 2;
        display.setCursor(PANEL_X, y);
        if (gps.hasFix()) {
            display.setTextColor(Display.GREEN, Display.BLACK);
            display.print("FIX   ");
        } else {
            display.setTextColor(Display.RED, Display.BLACK);
            display.print("NO FIX");
        }
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.print(' ');
        printPadded(gps.satellitesUsed(), 2);
        display.print('/');
        printInt(gps.satellitesInView());
        display.print("  ");

        y += LINE;
        label(y, "LAT ");
        printDegrees(gps.latitudeMicrodegrees());
        y += LINE;
        label(y, "LON ");
        printDegrees(gps.longitudeMicrodegrees());
        y += LINE;
        label(y, "ALT ");
        printTenths(gps.altitudeCentimetres() / 10);
        display.print("m   ");
        y += LINE;
        label(y, "SPD ");
        printTenths(gps.speedKilometresPerHourTenths());
        display.print("km/h  ");
        y += LINE;
        label(y, "UTC ");
        printPadded(gps.utcHours(), 2);
        display.print(':');
        printPadded(gps.utcMinutes(), 2);
        display.print(':');
        printPadded(gps.utcSeconds(), 2);

        y += LINE + 2;
        display.setCursor(PANEL_X, y);
        display.setTextColor(ORANGE, Display.BLACK);
        display.print(radioReady ? "LoRa 868 SF9" : "LoRa OFF    ");
        y += LINE;
        label(y, "TX ");
        printInt(sent);
        display.print(" RX ");
        printInt(heard);
        display.print("   ");
        y += LINE;
        display.setCursor(PANEL_X, y);
        display.setTextColor(Display.CYAN, Display.BLACK);
        if (peerKnown && gps.hasFix()) {
            locatePeer();
            display.print("PEER ");
            printInt(peerDistanceMetres);
            display.print("m ");
            printPadded(peerBearing, 3);
            display.print("   ");
        } else if (heard > 0) {
            printPayload();
        }
    }

    private void label(int y, String text) {
        display.setCursor(PANEL_X, y);
        display.setTextColor(GREY, Display.BLACK);
        display.print(text);
        display.setTextColor(Display.WHITE, Display.BLACK);
    }

    private void printPayload() {
        for (int i = 0; i < SHOWN_PAYLOAD; i++) {
            int value = i < receivedLength ? received[i] & 0xFF : ' ';
            display.print(value >= 32 && value < 127 ? (char) value : '.');
        }
    }

    private void log() {
        Serial.print("gps sentences=");
        Serial.print(gps.sentenceCount());
        Serial.print(" fix=");
        Serial.print(gps.fixQuality());
        Serial.print(" used=");
        Serial.print(gps.satellitesUsed());
        Serial.print(" view=");
        Serial.print(gps.satellitesInView());
        Serial.print(" utc=");
        Serial.print(gps.utcHours());
        Serial.print(':');
        Serial.print(gps.utcMinutes());
        Serial.print(':');
        Serial.print(gps.utcSeconds());
        if (radioReady) {
            Serial.print(" rssi=");
            Serial.print(radio.currentRssi());
        }
        Serial.print(" tx=");
        Serial.print(sent);
        Serial.print(" rx=");
        Serial.println(heard);
    }

    /** Microdegrees as {@code -ddd.ddddd}, padded to a fixed width so a shorter value overwrites a longer one. */
    private void printDegrees(int microdegrees) {
        int magnitude = Math.abs(microdegrees);
        display.print(microdegrees < 0 ? '-' : ' ');
        printPadded(magnitude / 1_000_000, 3);
        display.print('.');
        int fraction = magnitude % 1_000_000 / 10;
        for (int divisor = 10_000; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + fraction / divisor % 10));
        }
    }

    private void printTenths(int tenths) {
        if (tenths < 0) {
            display.print('-');
        }
        int magnitude = Math.abs(tenths);
        printInt(magnitude / 10);
        display.print('.');
        display.print((char) ('0' + magnitude % 10));
    }

    private void printInt(int value) {
        if (value < 0) {
            display.print('-');
        }
        int magnitude = Math.abs(value);
        int divisor = 1;
        while (magnitude / divisor >= 10) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + magnitude / divisor % 10));
        }
    }

    /** {@code value} right-aligned in {@code width} characters, padded with zeros. */
    private void printPadded(int value, int width) {
        int divisor = 1;
        for (int i = 1; i < width; i++) {
            divisor *= 10;
        }
        int magnitude = Math.abs(value);
        while (magnitude / divisor >= 10) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + magnitude / divisor % 10));
        }
    }

    private static int rimX(int degrees, int radius) {
        return SKY_X + (int) Math.round(Math.sin(degrees * Math.PI / 180.0) * radius);
    }

    private static int rimY(int degrees, int radius) {
        return SKY_Y - (int) Math.round(Math.cos(degrees * Math.PI / 180.0) * radius);
    }

    /** Bresenham's line, pixel by pixel. */
    private void line(int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int stepX = x0 < x1 ? 1 : -1;
        int stepY = y0 < y1 ? 1 : -1;
        int error = dx + dy;
        int x = x0;
        int y = y0;
        while (true) {
            display.drawPixel(x, y, color);
            if (x == x1 && y == y1) {
                return;
            }
            int doubled = 2 * error;
            if (doubled >= dy) {
                error += dy;
                x += stepX;
            }
            if (doubled <= dx) {
                error += dx;
                y += stepY;
            }
        }
    }

    private int skipField(int start) {
        if (start < 0) {
            return -1;
        }
        for (int i = start; i < receivedLength; i++) {
            if (received[i] == ',') {
                return i + 1;
            }
        }
        return -1;
    }

    private int parseInt(int start, int end) {
        boolean negative = start < end && received[start] == '-';
        int value = 0;
        for (int i = negative ? start + 1 : start; i < end; i++) {
            int digit = received[i] - '0';
            if (digit < 0 || digit > 9) {
                return 0;
            }
            value = value * 10 + digit;
        }
        return negative ? -value : value;
    }

    private static int appendText(byte[] buffer, int at, String text) {
        int position = at;
        for (int i = 0; i < text.length(); i++) {
            buffer[position++] = (byte) text.charAt(i);
        }
        return position;
    }

    private static int appendInt(byte[] buffer, int at, int value) {
        int position = at;
        if (value < 0) {
            buffer[position++] = '-';
        }
        int magnitude = Math.abs(value);
        int divisor = 1;
        while (magnitude / divisor >= 10) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            buffer[position++] = (byte) ('0' + magnitude / divisor % 10);
        }
        return position;
    }
}
