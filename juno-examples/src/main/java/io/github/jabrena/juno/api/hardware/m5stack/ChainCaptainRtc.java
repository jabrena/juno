package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Rtc;
import io.github.jabrena.juno.util.Delay;

import java.time.LocalDateTime;

/**
 * Sets the Chain Captain's real-time clock to Madrid time from the network and then shows it. At startup the board
 * joins Wi-Fi with {@code wifi.ssid} and {@code wifi.password} from its secret store (provision them with
 * {@code juno:secret}), reads UTC over SNTP with {@link LocalDateTime#now()}, moves it to Madrid time (UTC+1, or UTC+2
 * in summer time) and writes it into the clock through {@link MCU#getRtc()}. Without Wi-Fi the clock keeps the time it
 * already had. Then the date and time read back from the clock are shown on the display and over USB serial once per
 * second; the clock keeps counting from its backup supply while the board is off. The clock holds local time, so it
 * is one hour off after a summer-time change until the next start resynchronises it.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainRtc {
    private static final int MAX_CONNECTION_SECONDS = 30;
    /** Central European Time, Madrid's winter offset from UTC. */
    private static final int MADRID_WINTER_OFFSET_HOURS = 1;
    /** Central European Summer Time. */
    private static final int MADRID_SUMMER_OFFSET_HOURS = 2;
    /** The EU switches summer time at 01:00 UTC on the last Sunday of March and of October. */
    private static final int SUMMER_TIME_SWITCH_HOUR_UTC = 1;
    private static final int[] MONTH_OFFSETS = {0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4};

    private ChainCaptainRtc() {
    }

    /** Synchronises the clock over SNTP once, then reports it repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Rtc rtc = MCU.getRtc();
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(12, 12);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Madrid time");
        status(display, "Wi-Fi...", Display.WHITE);

        String source = synchronise(rtc);
        status(display, source, Display.GREEN);

        while (true) {
            LocalDateTime now = rtc.now();

            display.setTextColor(Display.YELLOW, Display.BLACK);
            display.setTextSize(3);
            display.setCursor(30, 80);
            printDigits(display, now.getYear(), 4);
            display.print('-');
            printDigits(display, now.getMonthValue(), 2);
            display.print('-');
            printDigits(display, now.getDayOfMonth(), 2);
            display.setTextSize(4);
            display.setCursor(24, 130);
            printDigits(display, now.getHour(), 2);
            display.print(':');
            printDigits(display, now.getMinute(), 2);
            display.print(':');
            printDigits(display, now.getSecond(), 2);

            Serial.print("RTC ");
            Serial.print(now.toString());
            Serial.print(" (");
            Serial.print(source);
            Serial.println(")");
            Delay.millis(1000);
        }
    }

    /** Joins Wi-Fi, reads UTC over SNTP and sets the clock to Madrid time; returns where the clock's time comes from. */
    private static String synchronise(Rtc rtc) {
        SecretStore secrets = MCU.getSecretStore();
        Wifi wifi = MCU.getWifi();
        wifi.begin(secrets.getString("wifi.ssid"), secrets.getString("wifi.password"));
        int seconds = 0;
        while (wifi.status() != Wifi.STATUS_CONNECTED && seconds < MAX_CONNECTION_SECONDS) {
            Delay.millis(1000);
            seconds = seconds + 1;
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            return "no Wi-Fi, kept";
        }
        LocalDateTime utc = LocalDateTime.now();
        if (utc.equals(LocalDateTime.MIN)) {
            return "no SNTP, kept";
        }
        int offset = isSummerTime(utc) ? MADRID_SUMMER_OFFSET_HOURS : MADRID_WINTER_OFFSET_HOURS;
        LocalDateTime madrid = utc.plusHours(offset);
        Serial.print("SNTP UTC ");
        Serial.print(utc.toString());
        Serial.print(" -> Madrid UTC+");
        Serial.println(offset);
        return rtc.set(madrid) ? (offset == MADRID_SUMMER_OFFSET_HOURS ? "SNTP, CEST" : "SNTP, CET") : "RTC write failed";
    }

    /** Whether {@code utc} falls in EU summer time: from the last Sunday of March to the last Sunday of October. */
    private static boolean isSummerTime(LocalDateTime utc) {
        int month = utc.getMonthValue();
        if (month < 3 || month > 10) {
            return false;
        }
        if (month > 3 && month < 10) {
            return true;
        }
        int switchDay = lastSunday(utc.getYear(), month);
        boolean afterSwitch = utc.getDayOfMonth() > switchDay
                || utc.getDayOfMonth() == switchDay && utc.getHour() >= SUMMER_TIME_SWITCH_HOUR_UTC;
        return month == 3 ? afterSwitch : !afterSwitch;
    }

    /** The day of the month of the last Sunday of {@code month} (March or October, both 31 days long). */
    private static int lastSunday(int year, int month) {
        return 31 - dayOfWeek(year, month, 31);
    }

    /** The day of the week, 0 for Sunday, of a Gregorian date (Sakamoto's method). */
    private static int dayOfWeek(int year, int month, int day) {
        int y = month < 3 ? year - 1 : year;
        return (y + y / 4 - y / 100 + y / 400 + MONTH_OFFSETS[month - 1] + day) % 7;
    }

    private static void status(Display display, String text, int color) {
        display.setTextSize(2);
        display.setCursor(12, 200);
        display.setTextColor(color, Display.BLACK);
        display.print(text);
        display.print("        ");
    }

    /** Prints {@code value} zero-padded to {@code digits} characters without allocating a String. */
    private static void printDigits(Display display, int value, int digits) {
        int divisor = 1;
        for (int digit = 1; digit < digits; digit++) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            display.print((char) ('0' + value / divisor % 10));
        }
    }
}
