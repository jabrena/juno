package io.github.jabrena.juno.hardware.device.grove;

import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.serial.Uart;

/**
 * Pin map for Seeed's passive <a href="https://wiki.seeedstudio.com/Grove_Base_Hat_for_Raspberry_Pi/">Grove Base Hat
 * for Raspberry Pi</a> on the 40-pin header of an Arduino Portenta Hat Carrier with a Portenta H7. The hat adds no
 * protocol for its digital, I2C and UART sockets: each one is an ordinary header pin or bus, so these resolved pins
 * can be passed directly to a Grove driver such as {@code GroveDht11} or to {@link Gpio}, {@link #getI2c()} to an I2C
 * driver such as {@code GroveAs5600}, and {@link #getUart()} to a serial one. A socket carries two wires: the getter
 * named after the socket returns its {@code SIG} pin, and the getter named after the next GPIO number its second wire
 * ({@code getD5()} and {@code getD6()} for the {@code D5} socket), which a two-signal module such as
 * {@code GroveDualButton} uses.
 *
 * <p>A digital socket's label is the Raspberry Pi GPIO number of its {@code SIG} wire ({@code D5} is GPIO5, header
 * pin 29), and the carrier routes that header pin to a Portenta pin:
 *
 * <pre>
 *  Socket  SIG     Header  Carrier net   Portenta pin        Juno name   Second wire
 *  ------  ------  ------  ------------  ------------------  ----------  -------------------------
 *  D5      GPIO5   29      RX1           PA10 (Serial1 RX)   D13         GPIO6  = pin 31 = D3
 *  D16     GPIO16  36      PWM5          PK1                 D1          GPIO17 = pin 11 (GPIO2)
 *  D22     GPIO22  15      SAI D0        PI6                 GPIO160     GPIO23 = pin 16 = GPIO159
 *  D24     GPIO24  18      SAI FS        PI7                 GPIO161     GPIO25 = pin 22 = D5
 *  D26     GPIO26  37      PWM6          PH15                D0          GPIO27 = pin 13 (GPIO6)
 *  PWM     GPIO12  32      TX1           PA9  (Serial1 TX)   GPIO14      GPIO13 = pin 33 = D2
 * </pre>
 *
 * <p>The three {@code I2C} sockets share one bus, header pins 3 (SDA) and 5 (SCL): the H7's I2C2 (PH12/PH11), the
 * core's {@code Wire2}. The {@code UART} socket is header pins 10 (RX) and 8 (TX), the H7's {@code Serial3}. Both
 * belong to the carrier's header, so the hat takes them from {@link PortentaHatCarrier#getI2c()} and
 * {@link PortentaHatCarrier#getUart()} and hands them on as {@link #getI2c()} and {@link #getUart()}.
 *
 * <p>Not mapped: the {@code D18} socket's {@code SIG} is header pin 12, the carrier's I2S clock, which has no pin in
 * the H7 core's table, and the {@code A0}..{@code A6} sockets are read by the hat's own microcontroller.
 *
 * <p>How the boards stack, side view. The hat's female header goes on the carrier's 40-pin header (J5), pin 1 on pin
 * 1; the carrier's DIP switch and microSD slot are unaffected. The MHS-3.5 display uses the same header, so the two
 * hats do not stack together.
 *
 * <pre>
 *               Grove module (e.g. Temperature &amp; Humidity Sensor v1.2, DHT11)
 *                      |  4-wire Grove cable
 *                      v
 *   +--[ D5 ]------------------------------------------+   Grove Base Hat for Raspberry Pi
 *   +=====================||||||||||||||||||||=========+   2x20 female header
 *                         ||||||||||||||||||||
 *   +=====================||||||||||||||||||||=========+   J5: Raspberry Pi 40-pin header
 *   |  Portenta Hat Carrier (ASX00049)                 |
 *   |        +---------------------------+             |
 *   |        |  Portenta H7 (J1/J2, HD)  |   [USB-C]   |
 *   |        +---------------------------+             |
 *   +--------------------------------------------------+
 * </pre>
 *
 * <p>The hat seen from above, 40-pin header at the top (pin 1 on the left), each socket's pins as printed beside it.
 * Every socket takes 3.3 V. Sockets marked {@code *} have a getter here; the others are not reachable yet.
 *
 * <pre>
 * +-[ 1 o o o o o o o o o o o o o o o o o o o o 39 ]---------------------+
 * |  PWM *     D5 *      D16 *     D18       A0        A2               |
 * |  [12  ]    [5   ]    [16  ]    [18  ]    [A0  ]    [A2  ]           |
 * |  [13  ]    [6   ]    [17  ]    [19  ]    [A1  ]    [A3  ]           |
 * |  [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]           |
 * |  [GND ]    [GND ]    [GND ]    [GND ]    [GND ]    [GND ]           |
 * |                                                                     |
 * |  UART *    D22 *     D24 *     D26 *     A4        A6               |
 * |  [RX  ]    [22  ]    [24  ]    [26  ]    [A4  ]    [A6  ]           |
 * |  [TX  ]    [23  ]    [25  ]    [27  ]    [A5  ]    [A7  ]           |
 * |  [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]           |
 * |  [GND ]    [GND ]    [GND ]    [GND ]    [GND ]    [GND ]           |
 * |                                                                     |
 * |            I2C *     I2C *     I2C *          SWD  3V3 10 9 11 GND  |
 * |            [SCL ]    [SCL ]    [SCL ]              3V3 RST DIO CLK  |
 * |            [SDA ]    [SDA ]    [SDA ]                               |
 * |            [3V3 ]    [3V3 ]    [3V3 ]                               |
 * |            [GND ]    [GND ]    [GND ]                               |
 * +---------------------------------------------------------------------+
 * </pre>
 *
 * <p>The carrier's 40-pin header seen from above, with the pins this class uses marked by the socket they feed:
 *
 * <pre>
 *                    3V3  1 o o 2   5V
 *  I2C2 SDA PH12     I2C  3 o o 4   5V
 *  I2C2 SCL PH11     I2C  5 o o 6   GND
 *              PWM0 = D6  7 o o 8   TX3 PJ8    UART TX
 *                    GND  9 o o 10  RX3 PJ9    UART RX
 *        GPIO2   D16 2nd 11 o o 12  I2S CK  D18, not mapped
 *        GPIO6   D26 2nd 13 o o 14  GND
 *       SAI D0 PI6   D22 15 o o 16  SAI CK PI5   D22 2nd
 *                    3V3 17 o o 18  SAI FS PI7   D24
 *              SPI1 COPI 19 o o 20  GND
 *              SPI1 CIPO 21 o o 22  PWM1 = D5   D24 2nd
 *               SPI1 SCK 23 o o 24  SPI1 CE
 *                    GND 25 o o 26  PWM2 = D4
 *               I2C0 SDA 27 o o 28  I2C0 SCL
 *           RX1 D13   D5 29 o o 30  GND
 *     PWM3 = D3   D5 2nd 31 o o 32  TX1 D14   PWM
 *    PWM4 = D2   PWM 2nd 33 o o 34  GND
 *                 I2S WS 35 o o 36  PWM5 = D1   D16
 *        PWM6 = D0   D26 37 o o 38  I2S SDI
 *                    GND 39 o o 40  I2S SDO
 * </pre>
 *
 * <p>A Grove digital socket and the module cable, here the Temperature &amp; Humidity Sensor v1.2 on {@code D5}. The
 * sensor only uses {@code SIG}; the hat powers it at 3.3 V, which the DHT11 accepts.
 *
 * <pre>
 *    Hat socket D5           Grove cable        DHT11 module (v1.2)
 *   +-----------------+
 *   | SIG  GPIO5 (29) |---- yellow --------------- SIG
 *   | 2nd  GPIO6 (31) |---- white  --------------- NC
 *   | VCC  3V3        |---- red    --------------- VCC
 *   | GND             |---- black  --------------- GND
 *   +-----------------+
 * </pre>
 *
 * <p>A module that uses both wires, here the Dual Button on {@code D5}: pass {@link #getD5()} and {@link #getD6()}.
 *
 * <pre>
 *    Hat socket D5           Grove cable        Dual Button module
 *   +-----------------+
 *   | SIG  GPIO5 (29) |---- yellow --------------- button 1
 *   | 2nd  GPIO6 (31) |---- white  --------------- button 2
 *   | VCC  3V3        |---- red    --------------- VCC
 *   | GND             |---- black  --------------- GND
 *   +-----------------+
 * </pre>
 *
 * <p>An I2C module, here the 12-bit Magnetic Rotary Position Sensor (AS5600), in any of the three {@code I2C}
 * sockets:
 *
 * <pre>
 *    Hat socket I2C          Grove cable        AS5600 module
 *   +-----------------+
 *   | SCL  pin 5      |---- yellow --------------- SCL
 *   | SDA  pin 3      |---- white  --------------- SDA
 *   | VCC  3V3        |---- red    --------------- VCC
 *   | GND             |---- black  --------------- GND
 *   +-----------------+
 * </pre>
 *
 * <p>Create it once, at startup, on the carrier it is plugged into, and pass its pins and ports to the modules'
 * drivers:
 *
 * <pre>{@code
 * GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
 * GroveDht11 dht11 = new GroveDht11(hat.getD5());
 * GroveAs5600 encoder = new GroveAs5600(hat.getI2c());
 * }</pre>
 *
 * @since 0.3.0
 */
public final class GroveBaseHat {
    private final I2c i2c;
    private final Uart uart;
    private final int d5;
    private final int d16;
    private final int d22;
    private final int d24;
    private final int d26;
    private final int pwm;
    private final int d6;
    private final int d23;
    private final int d25;
    private final int d13;

    /** Creates the hat handle on a Portenta Hat Carrier on the board's own pins. Create it once, at startup. */
    public GroveBaseHat() {
        this(new PortentaHatCarrier());
    }

    /**
     * Creates the hat handle on {@code carrier}: its GPIO pins, and the I2C bus and serial port on its header, which
     * may be mocked in a unit test. Create it once, at startup, and reuse it.
     */
    public GroveBaseHat(PortentaHatCarrier carrier) {
        Gpio gpio = carrier.getGpio();
        i2c = carrier.getI2c();
        uart = carrier.getUart();
        d5 = gpio.digitalPin("D13");
        d16 = gpio.digitalPin("D1");
        d22 = gpio.digitalPin("GPIO160");
        d24 = gpio.digitalPin("GPIO161");
        d26 = gpio.digitalPin("D0");
        pwm = gpio.digitalPin("GPIO14");
        d6 = gpio.digitalPin("D3");
        d23 = gpio.digitalPin("GPIO159");
        d25 = gpio.digitalPin("D5");
        d13 = gpio.digitalPin("D2");
    }

    /**
     * The I2C bus behind the hat's three I2C sockets: header pins 3 and 5, the H7's I2C2 ({@code Wire2}). The same
     * instance on every call; a driver such as {@code GroveAs5600} starts it.
     */
    public I2c getI2c() {
        return i2c;
    }

    /**
     * The serial port behind the hat's UART socket: header pins 10 (RX) and 8 (TX), the H7's {@code Serial3}. The same
     * instance on every call; call its {@link Uart#begin(int)} with the module's baud rate once before using it.
     */
    public Uart getUart() {
        return uart;
    }

    /** The Portenta pin behind the D5 socket: header pin 29, the H7's {@code Serial1} RX, D13 (PA10). */
    public int getD5() {
        return d5;
    }

    /** The Portenta pin behind the D16 socket: header pin 36, PWM5, D1. */
    public int getD16() {
        return d16;
    }

    /** The Portenta pin behind the D22 socket: header pin 15, PI6 (raw index 160). */
    public int getD22() {
        return d22;
    }

    /**
     * The Portenta pin behind the D24 socket: header pin 18, PI7 (raw index 161), also the data/command line of a
     * display HAT ({@code PortentaHatCarrier.getLcdDataCommand()}).
     */
    public int getD24() {
        return d24;
    }

    /** The Portenta pin behind the D26 socket: header pin 37, PWM6, D0. */
    public int getD26() {
        return d26;
    }

    /** The Portenta pin behind the PWM socket: header pin 32, the H7's {@code Serial1} TX, D14 (PA9). */
    public int getPwm() {
        return pwm;
    }

    /** The second wire of the D5 socket: Raspberry Pi GPIO6, header pin 31, PWM3, D3. */
    public int getD6() {
        return d6;
    }

    /** The second wire of the D22 socket: Raspberry Pi GPIO23, header pin 16, PI5 (raw index 159). */
    public int getD23() {
        return d23;
    }

    /** The second wire of the D24 socket: Raspberry Pi GPIO25, header pin 22, PWM1, D5. */
    public int getD25() {
        return d25;
    }

    /** The second wire of the PWM socket: Raspberry Pi GPIO13, header pin 33, PWM4, D2. */
    public int getD13() {
        return d13;
    }
}
