package io.github.jabrena.juno.hardware.device.gps;

import io.github.jabrena.juno.hardware.serial.Uart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("NmeaGps")
class NmeaGpsTest {

    @Nested
    @DisplayName("Streaming from the port")
    class Streaming {
        @Test
        @DisplayName("Decodes every checksum-valid sentence the port holds and ignores noise between them")
        void shouldDecodeSentencesFromPort() {
            FakeUart uart = new FakeUart("garbage" + line("GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,")
                    + line("GNRMC,123519.00,A,4807.038,N,01131.000,E,022.4,084.4,230394,,,A"));
            NmeaGps gps = new NmeaGps(uart);
            gps.begin(115_200);

            assertThat(gps.poll()).isEqualTo(2);
            assertThat(uart.baud).isEqualTo(115_200);
            assertThat(gps.sentenceCount()).isEqualTo(2);
            assertThat(gps.hasFix()).isTrue();
            assertThat(gps.latitudeMicrodegrees()).isEqualTo(48_117_300);
            assertThat(gps.longitudeMicrodegrees()).isEqualTo(11_516_667);
            assertThat(gps.altitudeCentimetres()).isEqualTo(54_540);
            assertThat(gps.satellitesUsed()).isEqualTo(8);
            assertThat(gps.hdopHundredths()).isEqualTo(90);
            assertThat(gps.utcHours()).isEqualTo(12);
            assertThat(gps.utcMinutes()).isEqualTo(35);
            assertThat(gps.utcSeconds()).isEqualTo(19);
            assertThat(gps.utcDay()).isEqualTo(23);
            assertThat(gps.utcMonth()).isEqualTo(3);
            assertThat(gps.utcYear()).isEqualTo(2094);
            assertThat(gps.hasTime()).isTrue();
            assertThat(gps.hasDate()).isTrue();
            assertThat(gps.speedKnotsHundredths()).isEqualTo(2_240);
            assertThat(gps.speedKilometresPerHourTenths()).isEqualTo(414);
            assertThat(gps.courseHundredths()).isEqualTo(8_440);
        }

        @Test
        @DisplayName("Keeps a sentence split across polls and drops one longer than the buffer")
        void shouldJoinPartialSentencesAndDropOverflow() {
            String gga = line("GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,");
            FakeUart uart = new FakeUart(gga.substring(0, 20));
            NmeaGps gps = new NmeaGps(uart);

            assertThat(gps.poll()).isZero();
            uart.feed(gga.substring(20) + "$GPTXT," + "X".repeat(120) + "*00\r\n");

            assertThat(gps.poll()).isEqualTo(1);
            assertThat(gps.hasFix()).isTrue();
        }

        @Test
        @DisplayName("Reads the Cap LoRa-1262's indoor cold-start burst as no fix and no satellites")
        void shouldReadColdStartBurst() {
            String burst = "$GPRMC,,V,,,,,,,,,,N,V*29\r\n$GPVTG,,,,,,,,,N*30\r\n$GPGGA,,,,,,0,00,25.5,,,,,,*7A\r\n"
                    + "$GPGSA,A,1,,,,,,,,,,,,,25.5,25.5,25.5,1*1F\r\n$GPGSV,1,1,00,1*64\r\n$GPGLL,,,,,,V,N*64\r\n"
                    + "$GPZDA,,,,,,*48\r\n$GPTXT,01,01,01,ANTENNA OPEN*25\r\n";
            NmeaGps gps = new NmeaGps(new FakeUart(burst));

            assertThat(gps.poll()).isEqualTo(8);
            assertThat(gps.hasFix()).isFalse();
            assertThat(gps.hasTime()).isFalse();
            assertThat(gps.hasDate()).isFalse();
            assertThat(gps.satellitesInView()).isZero();
            assertThat(gps.hdopHundredths()).isEqualTo(2_550);
            assertThat(gps.speedKnotsHundredths()).isZero();
        }
    }

    @Nested
    @DisplayName("Satellites in view")
    class SatellitesInView {
        @Test
        @DisplayName("Collects GSV satellites from several constellations, with and without a signal id")
        void shouldCollectSatellitesAcrossConstellations() {
            NmeaGps gps = new NmeaGps();
            decode(gps, "GPGSV,2,1,05,01,40,083,46,02,17,308,,12,07,344,39,14,22,228,45,1");
            decode(gps, "GPGSV,2,2,05,30,85,005,31");
            decode(gps, "BDGSV,1,1,01,07,55,120,28");
            decode(gps, "GLGSV,1,1,01,65,10,010,");
            decode(gps, "GAGSV,1,1,01,11,30,200,33");
            decode(gps, "GQGSV,1,1,01,02,60,150,40");
            decode(gps, "QZGSV,1,1,01,03,61,151,41");
            decode(gps, "GBGSV,1,1,01,08,20,100,22");
            decode(gps, "XXGSV,1,1,01,09,05,050,10");

            assertThat(gps.satellitesInView()).isEqualTo(12);
            assertThat(gps.satelliteSystem(0)).isEqualTo(NmeaGps.SYSTEM_GPS);
            assertThat(gps.satellitePrn(0)).isEqualTo(1);
            assertThat(gps.satelliteElevation(0)).isEqualTo(40);
            assertThat(gps.satelliteAzimuth(0)).isEqualTo(83);
            assertThat(gps.satelliteSnr(0)).isEqualTo(46);
            assertThat(gps.satelliteSnr(1)).isZero();
            assertThat(gps.satellitePrn(4)).isEqualTo(30);
            assertThat(gps.satelliteSystem(5)).isEqualTo(NmeaGps.SYSTEM_BEIDOU);
            assertThat(gps.satelliteSystem(6)).isEqualTo(NmeaGps.SYSTEM_GLONASS);
            assertThat(gps.satelliteSystem(7)).isEqualTo(NmeaGps.SYSTEM_GALILEO);
            assertThat(gps.satelliteSystem(8)).isEqualTo(NmeaGps.SYSTEM_QZSS);
            assertThat(gps.satelliteSystem(9)).isEqualTo(NmeaGps.SYSTEM_QZSS);
            assertThat(gps.satelliteSystem(10)).isEqualTo(NmeaGps.SYSTEM_BEIDOU);
            assertThat(gps.satelliteSystem(11)).isEqualTo(NmeaGps.SYSTEM_OTHER);
        }

        @Test
        @DisplayName("Updates a satellite in place and drops it after three RMC epochs without it")
        void shouldUpdateAndAgeSatellites() {
            NmeaGps gps = new NmeaGps();
            decode(gps, "GPGSV,1,1,02,01,40,083,46,02,17,308,20");
            decode(gps, "GPRMC,,V,,,,,,,,,,N");
            decode(gps, "GPGSV,1,1,01,01,41,084,47");

            assertThat(gps.satellitesInView()).isEqualTo(2);
            assertThat(gps.satelliteElevation(0)).isEqualTo(41);

            for (int epoch = 0; epoch < 3; epoch++) {
                decode(gps, "GPRMC,,V,,,,,,,,,,N");
                decode(gps, "GPGSV,1,1,01,01,41,084,47");
            }
            decode(gps, "GPRMC,,V,,,,,,,,,,N");

            assertThat(gps.satellitesInView()).isEqualTo(1);
            assertThat(gps.satellitePrn(0)).isEqualTo(1);
        }

        @Test
        @DisplayName("Stops adding satellites once the table is full")
        void shouldCapSatelliteTable() {
            NmeaGps gps = new NmeaGps();
            for (int prn = 1; prn <= NmeaGps.MAX_SATELLITES + 4; prn++) {
                decode(gps, "GPGSV,1,1,01," + prn + ",10,010,20");
            }

            assertThat(gps.satellitesInView()).isEqualTo(NmeaGps.MAX_SATELLITES);
        }
    }

    @Nested
    @DisplayName("Validation")
    class Validation {
        @Test
        @DisplayName("Rejects sentences without a valid checksum, too long or with a bad length")
        void shouldRejectMalformedSentences() {
            NmeaGps gps = new NmeaGps();
            byte[] valid = bytes(line("GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,").trim());
            byte[] wrongChecksum = valid.clone();
            wrongChecksum[wrongChecksum.length - 1] = '0';
            byte[] badHex = valid.clone();
            badHex[badHex.length - 2] = 'G';

            assertThat(gps.decode(wrongChecksum, wrongChecksum.length)).isFalse();
            assertThat(gps.decode(badHex, badHex.length)).isFalse();
            assertThat(gps.decode(valid, -1)).isFalse();
            assertThat(gps.decode(valid, valid.length + 1)).isFalse();
            assertThat(gps.decode(new byte[101], 101)).isFalse();
            assertThat(gps.decode(bytes("$GPGGA*00"), 5)).isFalse();
            assertThat(gps.decodedFix()).isFalse();
            assertThat(gps.sentenceCount()).isZero();
        }

        @Test
        @DisplayName("Clears the fix when a GGA reports none or carries a malformed field")
        void shouldClearFixOnBadGga() {
            NmeaGps gps = new NmeaGps();
            decode(gps, "GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,");
            assertThat(gps.decodedFix()).isTrue();

            decode(gps, "GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,,M,46.9,M,,");
            assertThat(gps.hasFix()).isFalse();
            assertThat(gps.latitudeMicrodegrees()).isEqualTo(48_117_300);

            decode(gps, "GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,");
            decode(gps, "GPRMC,123519,A,4807.038,N,01131.000,E,x,y,2303");
            assertThat(gps.decodedFix()).isFalse();
            assertThat(gps.hasFix()).isTrue();
            assertThat(gps.hasDate()).isFalse();
            assertThat(gps.speedKnotsHundredths()).isZero();
            assertThat(gps.courseHundredths()).isZero();
        }

        @Test
        @DisplayName("Rejects malformed coordinates, altitudes and hemispheres")
        void shouldRejectMalformedCoordinates() {
            String[] invalid = {
                "GPGGA,1,4807.038,X,01131.000,E,1,08,0.9,545.4,M,,M,,",
                "GPGGA,1,4807.038,N,01131.000,E,1,08,0.9,-,M,,M,,",
                "GPGGA,1,4807.038,N,01131.000,E,1,08,0.9,.,M,,M,,",
                "GPGGA,1,4807.038,NN,01131.000,E,1,08,0.9,545.4,M,,M,,",
                "GPGGA,1,07.038,N,01131.000,E,1,08,0.9,545.4,M,,M,,",
                "GPGGA,1,123456.038,N,01131.000,E,1,08,0.9,545.4,M,,M,,",
                "GPGGA,1,4807.0x8,N,01131.000,E,1,08,0.9,545.4,M,,M,,",
                "GPGGA,1,4807.038,N,01131.000,E,1,1234567890,0.9,545.4,M,,M,,",
                "GPGGA,1,4807.038,N,01131.000,E,1,08,0.9,9999999999,M,,M,,",
                "GPGGA,1,4807.038,N,01131.000,E,1,08,0.9,99999999.99,M,,M,,",
            };
            for (String sentence : invalid) {
                NmeaGps gps = new NmeaGps();
                decode(gps, sentence);
                assertThat(gps.hasFix()).as(sentence).isFalse();
            }
        }

        @Test
        @DisplayName("Accepts southern and western hemispheres, negative altitudes and lower-case checksums")
        void shouldAcceptEdges() {
            NmeaGps gps = new NmeaGps();
            byte[] sentence = bytes("$GPGGA,0,4807.038,S,01131.000,W,2,08,0.9,-12.3,M,,M,,*7e");

            assertThat(gps.decode(sentence, sentence.length)).isTrue();
            assertThat(gps.latitudeMicrodegrees()).isEqualTo(-48_117_300);
            assertThat(gps.longitudeMicrodegrees()).isEqualTo(-11_516_667);
            assertThat(gps.altitudeCentimetres()).isEqualTo(-1_230);
            assertThat(gps.fixQuality()).isEqualTo(2);
        }

        @Test
        @DisplayName("A parser without a port has nothing to poll and ignores begin")
        void shouldIgnorePortlessPoll() {
            NmeaGps gps = new NmeaGps();
            gps.begin(9_600);

            assertThat(gps.poll()).isZero();
        }
    }

    private static void decode(NmeaGps gps, String body) {
        byte[] sentence = bytes(line(body).trim());
        assertThat(gps.decode(sentence, sentence.length)).as(body).isTrue();
    }

    /** {@code $body*hh\r\n}, with the checksum NMEA requires. */
    private static String line(String body) {
        int checksum = 0;
        for (int i = 0; i < body.length(); i++) {
            checksum ^= body.charAt(i);
        }
        return "$" + body + "*" + String.format("%02X", checksum) + "\r\n";
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** A port that delivers the text fed to it, then nothing; a -1 read ends a poll early. */
    private static final class FakeUart implements Uart {
        private final StringBuilder pending = new StringBuilder();
        private int baud;

        FakeUart(String text) {
            pending.append(text);
        }

        void feed(String text) {
            pending.append(text);
        }

        @Override
        public void begin(int baudRate) {
            baud = baudRate;
        }

        @Override
        public int available() {
            return pending.length();
        }

        @Override
        public int read() {
            if (pending.isEmpty()) {
                return -1;
            }
            char value = pending.charAt(0);
            pending.deleteCharAt(0);
            return value;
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
