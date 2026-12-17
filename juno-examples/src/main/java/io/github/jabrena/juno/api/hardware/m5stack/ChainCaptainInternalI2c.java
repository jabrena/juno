package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.internal.NativeM5InternalI2c;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Reads the Chain Captain's internal I2C peripherals that M5Unified starts at boot: the BMI270 IMU (acceleration,
 * rotation and die temperature) and the RX8130 real-time clock. The values go to USB serial and the display twice per
 * second; a ticking clock and about 1000 mg on the axis pointing down show both chips answer.
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainInternalI2c {
    private static final int BMI270_PRIMARY = 0x68;
    private static final int BMI270_SECONDARY = 0x69;
    private static final int BMI270_CHIP_ID = 0x24;
    private static final int BMI270_CHIP_ID_REGISTER = 0x00;
    private static final int BMI270_ACC_X = 0x0C;
    private static final int BMI270_GYR_X = 0x12;
    private static final int BMI270_TEMPERATURE = 0x22;
    /** M5Unified configures the accelerometer for +/-8 g. */
    private static final int ACC_FULL_SCALE_MG = 8000;
    /** M5Unified configures the gyroscope for +/-2000 degrees per second. */
    private static final int GYR_FULL_SCALE_DPS = 2000;

    private static final int RX8130 = 0x32;
    private static final int RX8130_SECONDS = 0x10;

    private static final int TOP = 32;
    private static final int LINE_HEIGHT = 22;

    private static int imuAddress;

    private ChainCaptainInternalI2c() {
    }

    /** Finds the IMU, then reports the IMU and the clock repeatedly. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        I2c bus = NativeM5InternalI2c.i2c();
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(12, 8);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Internal I2C");

        imuAddress = findImu(bus);
        Serial.print("BMI270 address: ");
        Serial.println(imuAddress);

        while (true) {
            reportImu(bus, display);
            reportClock(bus, display);
            Delay.millis(500);
        }
    }

    /** The address whose chip-id register reads 0x24, or -1 when no BMI270 answers. */
    private static int findImu(I2c bus) {
        if (bus.readRegister(BMI270_PRIMARY, BMI270_CHIP_ID_REGISTER) == BMI270_CHIP_ID) {
            return BMI270_PRIMARY;
        }
        if (bus.readRegister(BMI270_SECONDARY, BMI270_CHIP_ID_REGISTER) == BMI270_CHIP_ID) {
            return BMI270_SECONDARY;
        }
        return -1;
    }

    private static void reportImu(I2c bus, Display display) {
        display.setTextColor(Display.WHITE, Display.BLACK);
        if (imuAddress < 0) {
            display.setCursor(12, TOP);
            display.print("BMI270 missing");
            Serial.println("BMI270 missing");
            return;
        }
        int ax = scaled(bus, BMI270_ACC_X, ACC_FULL_SCALE_MG);
        int ay = scaled(bus, BMI270_ACC_X + 2, ACC_FULL_SCALE_MG);
        int az = scaled(bus, BMI270_ACC_X + 4, ACC_FULL_SCALE_MG);
        int gx = scaled(bus, BMI270_GYR_X, GYR_FULL_SCALE_DPS);
        int gy = scaled(bus, BMI270_GYR_X + 2, GYR_FULL_SCALE_DPS);
        int gz = scaled(bus, BMI270_GYR_X + 4, GYR_FULL_SCALE_DPS);
        int temperatureTenths = 230 + signed16(bus.readRegister16(imuAddress, BMI270_TEMPERATURE)) * 10 / 512;

        row(display, 0, "ax mg ", ax);
        row(display, 1, "ay mg ", ay);
        row(display, 2, "az mg ", az);
        row(display, 3, "gx dps", gx);
        row(display, 4, "gy dps", gy);
        row(display, 5, "gz dps", gz);
        display.setCursor(12, TOP + 6 * LINE_HEIGHT);
        display.print("temp C ");
        printTenths(display, temperatureTenths);

        Serial.print("acc mg ");
        Serial.print(ax);
        Serial.print(' ');
        Serial.print(ay);
        Serial.print(' ');
        Serial.print(az);
        Serial.print(" gyro dps ");
        Serial.print(gx);
        Serial.print(' ');
        Serial.print(gy);
        Serial.print(' ');
        Serial.print(gz);
        Serial.print(" temp C x10 ");
        Serial.println(temperatureTenths);
    }

    private static void reportClock(I2c bus, Display display) {
        int seconds = bcd(bus.readRegister(RX8130, RX8130_SECONDS) & 0x7F);
        int minutes = bcd(bus.readRegister(RX8130, RX8130_SECONDS + 1) & 0x7F);
        int hours = bcd(bus.readRegister(RX8130, RX8130_SECONDS + 2) & 0x3F);
        int day = bcd(bus.readRegister(RX8130, RX8130_SECONDS + 4) & 0x3F);
        int month = bcd(bus.readRegister(RX8130, RX8130_SECONDS + 5) & 0x1F);
        int year = 2000 + bcd(bus.readRegister(RX8130, RX8130_SECONDS + 6));

        display.setTextColor(Display.YELLOW, Display.BLACK);
        display.setCursor(12, TOP + 7 * LINE_HEIGHT);
        printNumber(display, year, 4);
        display.print('-');
        printNumber(display, month, 2);
        display.print('-');
        printNumber(display, day, 2);
        display.setCursor(12, TOP + 8 * LINE_HEIGHT);
        printNumber(display, hours, 2);
        display.print(':');
        printNumber(display, minutes, 2);
        display.print(':');
        printNumber(display, seconds, 2);

        Serial.print("RTC ");
        Serial.print(year);
        Serial.print('-');
        Serial.print(month);
        Serial.print('-');
        Serial.print(day);
        Serial.print(' ');
        Serial.print(hours);
        Serial.print(':');
        Serial.print(minutes);
        Serial.print(':');
        Serial.println(seconds);
    }

    private static int scaled(I2c bus, int register, int fullScale) {
        return signed16(bus.readRegister16(imuAddress, register)) * fullScale / 32768;
    }

    private static int signed16(int value) {
        return (short) value;
    }

    private static int bcd(int value) {
        return (value >> 4) * 10 + (value & 0x0F);
    }

    private static void row(Display display, int index, String label, int value) {
        display.setCursor(12, TOP + index * LINE_HEIGHT);
        display.print(label);
        display.print(' ');
        printSigned(display, value);
    }

    private static void printSigned(Display display, int value) {
        display.print(value < 0 ? '-' : ' ');
        printNumber(display, Math.abs(value), 5);
    }

    private static void printTenths(Display display, int tenths) {
        printSigned(display, tenths / 10);
        display.print('.');
        display.print((char) ('0' + Math.abs(tenths % 10)));
    }

    /** Prints {@code value} zero-padded to {@code digits} characters, without allocating a String. */
    private static void printNumber(Display display, int value, int digits) {
        int divisor = 1;
        for (int digit = 1; digit < digits; digit++) {
            divisor *= 10;
        }
        while (divisor > 0) {
            display.print((char) ('0' + value / divisor % 10));
            divisor /= 10;
        }
    }
}
