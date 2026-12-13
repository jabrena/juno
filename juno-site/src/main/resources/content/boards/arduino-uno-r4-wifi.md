---
title: "Arduino UNO R4 WiFi"
description: "Board notes for the Arduino UNO R4 WiFi (Renesas RA4M1) and what Juno supports on it."
layout: page
---

The UNO R4 WiFi keeps the classic UNO form factor and 5 V GPIO while replacing the UNO R3's 8-bit AVR with a 32-bit
Renesas RA4M1, and adds an ESP32-S3 module for Wi-Fi and Bluetooth, a 12 × 8 LED matrix and a Qwiic connector. Juno
compiles for the RA4M1 with its Thumb-2 backend; the `MCU` facade is the entry point for the board's
peripherals. The UNO R4 Minima is not a Juno target.

<img src="../../images/boards/arduino-uno-r4-wifi.png" alt="Arduino UNO R4 WiFi" width="280">

## Core specification

| Characteristic | UNO R4 WiFi |
|---|---:|
| Main microcontroller | Renesas R7FA4M1AB3CFM (RA4M1) |
| CPU architecture | 32-bit Arm Cortex-M4 with floating-point unit |
| CPU clock | 48 MHz |
| Program flash | 256 kB |
| SRAM | 32 kB |
| Logic and operating voltage | 5 V |
| Digital I/O | 14 pins, D0-D13 (6 with PWM) |
| Analog inputs | 6 pins, A0-A5, up to 14-bit resolution |
| USB connector | USB-C (native USB) |
| Built-in LED | D13 |
| Wireless coprocessor | ESP32-S3-MINI-1-N8 (Wi-Fi and Bluetooth) |
| Onboard LED matrix | 12 columns by 8 rows |
| Qwiic connector | Yes, 3.3 V I2C |
| Arduino CLI FQBN | `arduino:renesas_uno:unor4wifi` |
| Juno board id | `arduino-uno-r4-wifi` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput`, `analogRead`, `analogWrite` | ✓ | Resolve `D0`–`D13` and `A0`–`A5` through `MCU.getGpio()`; mode values are supplied by the same board context. | [`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) |
| `Delay`, `Clock`, `Serial` | ✓ | `Serial` over the native USB port. | |
| Double-precision `java.lang.Math` | ✓ | | [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Threads, `synchronized`, locks, `StructuredTaskScope`, `ScopedValue` | ✓ | | [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java), [`StructuredConcurrency`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/StructuredConcurrency.java) |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ | | |
| `UUID.randomUUID()` | ✓ | The RA4M1's Secure Crypto Engine true-random-number generator. | |
| `@Watchdog` | ✓ | The RA4M1 hardware watchdog. | |
| `SecretStore` | ✓ | `Esp32Nvs` in the ESP32-S3's NVS, through the core's `Preferences` library; needs coprocessor firmware 0.4.1 or later. Not a secure element — see [Secrets in a Secure Element](../../api/storage/secure-element). | [`SecretStoreCheck`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretStoreCheck.java) |
| Onboard LED matrix | ✓ | 12 × 8 through `MCU.getDisplay()`, a monochrome `Display`. | [`LedMatrixScrollingText`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/led/LedMatrixScrollingText.java) |
| USB HID mouse | ✓ | `MCU.getMouse()` through the Arduino `Mouse` library. | [`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) |
| `Servo` | ✓ | Through the Arduino `Servo` library. | [`ServoSweep`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/servo/ServoSweep.java) |
| Wi-Fi station and access point | ✓ | Through the ESP32-S3 and `WiFiS3`. | |
| `java.net.http` (HTTP and HTTPS) | ✓ | TLS runs in the ESP32-S3 coprocessor, with its firmware's root certificates; an `SSLContext` cannot add its own. | [`SingleHttpsGet`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/SingleHttpsGet.java) |
| `Json`, `JsonValue`, `JsonWriter` | ✓ | The smallest board with JSON support: read responses and request bodies with `Json.parse`, write bodies with `JsonWriter`. | [`WeatherTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/weather/WeatherTFT.java) |
| `HttpServer` (HTTP) | ✓ | Juno's own or the JDK `com.sun.net.httpserver` API; the JDK one dispatches on a virtual thread, so build it with `-Djuno.Xss=5120 -Djuno.Xmx=4096`. | [`UnoR4HttpServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/UnoR4HttpServerSD.java), [`HttpServerBacklight`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/HttpServerBacklight.java) |
| HTTPS server | — | The ESP32-S3 coprocessor's firmware offers TLS only to clients, and the RA4M1's 32 KB of RAM cannot hold a software TLS server's 16.7 KB record buffer. Serve HTTP, or put a TLS proxy in front of the board. | |
| `Smtp`, `Pop3Client` | ✓ | Implicit TLS and STARTTLS (STARTTLS needs the `ESP_SSLClient` library). | [`EmailClient`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/EmailClient.java) |
| Bluetooth LE (LEGO Powered Up) | ✓ | Through `ArduinoBLE`; see [LEGO](../../third-parties/lego-ecosystem). | |
| `SdCard` | ✓ | On a shield's microSD slot; see [Shields](#shields). | [`SdFileOperations`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/sd/SdFileOperations.java) |

## Features

These need only the UNO R4 WiFi and its USB-C cable.

### Blink the built-in LED

```java
DigitalOutput led = DigitalOutput.of(MCU.getGpio().getBuiltinLed());

while (true) {
    led.high();
    Delay.millis(500);
    led.low();
    Delay.millis(500);
}
```

[`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) is the complete program; it builds for any board, so pass
`-Djuno.board=arduino-uno-r4-wifi`.

### Scroll text on the LED matrix

The matrix is 12 columns by 8 rows. `MCU.getDisplay()` returns it as a `Display`: `print` draws text and `flush` sends the frame to the matrix:

```java
Display display = MCU.getDisplay();
display.setTextColor(Display.WHITE, Display.BLACK);

for (int offset = 12; offset >= -60; offset--) {
    display.fillScreen(Display.BLACK);
    display.setCursor(offset, 0);
    display.print("Hello, Juno");
    display.flush();
    Delay.millis(80);
}
```

`print` takes any `String`, and the matrix clips the text at its edges. [`LedMatrixScrollingText`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/led/LedMatrixScrollingText.java) scrolls a longer
message forever.

### USB HID mouse

`MCU.getMouse()` makes the board a USB mouse for the computer it is plugged into. Call `begin()` once, then
`move(x, y)` moves the pointer by that many pixels:

```java
Mouse mouse = MCU.getMouse();
mouse.begin();

while (true) {
    mouse.move(50, 0);   // right
    Delay.millis(1000);
    mouse.move(0, 50);   // down
    Delay.millis(1000);
    mouse.move(-50, 0);  // left
    Delay.millis(1000);
    mouse.move(0, -50);  // up
    Delay.millis(1000);
}
```

Once uploaded, the program keeps moving the pointer; disconnect the board or upload another program to stop it.
[`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) is the complete program.

## Shields

Seat each shield directly on the UNO R4 WiFi. Check which pins a shield uses before stacking two: the LCD Keypad
Shield's backlight and the Data Logger Shield's SD chip select are both D10.

### TFT Touch Shield

<img src="../../images/shields/shield-tft.png" alt="ELEGOO 2.8-inch TFT Touch Shield" width="280">

The ELEGOO 2.8" TFT touch shield is a 240 × 320 ILI9341 color display on an 8-bit parallel bus, with a resistive
touch panel and a microSD socket; it needs no extra Arduino library. `TftTouchShield` draws through `ParallelBus`, a
compiler intrinsic that writes a whole GPIO port per store through the RA4M1's port set/reset registers. The TFT Touch Shield
API, wiring and touch calibration are on the [Arduino Shields](../../third-parties/arduino-shields) page.

```java
TftTouchShield tft = new TftTouchShield();
tft.setRotation(TftTouchShield.LANDSCAPE);
tft.fillScreen(TftTouchShield.BLACK);
tft.setCursor(10, 10);
tft.setTextSize(2);
tft.setTextColor(TftTouchShield.YELLOW, TftTouchShield.BLACK);
tft.print("Hello, Juno");

while (true) {
    if (tft.readTouch()) {
        tft.fillCircle(tft.touchX(), tft.touchY(), 3, TftTouchShield.WHITE);
    }
}
```

[`TouchPaintTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/TouchPaintTFT.java) is a finger-paint program, and
[`WeatherTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/weather/WeatherTFT.java) a desk weather station that reads its Wi-Fi credentials from the
shield's microSD card (`TftTouchShield.getSdCard()` on the shield instance, chip select D10).

### Grove Base Shield

<img src="../../images/shields/shield-grove.png" alt="Grove Base Shield" width="280">

The Grove Base Shield is passive: every socket is an ordinary UNO pin, and `GroveBaseShield` names them so programs
don't hard-code numbers. Plug a Grove module in and pass the socket's getter to its driver; the socket supplies the
module's `GND` and `VCC`. A Grove DHT22 temperature and humidity sensor in the D4 socket:

```java
GroveBaseShield shield = new GroveBaseShield();
GroveDht22 dht = new GroveDht22();
int[] reading = new int[GroveDht22.READING_LENGTH];
int[] frame = new int[GroveDht22.FRAME_LENGTH];

if (dht.read(shield.getD4(), reading, reading.length, frame, frame.length)) {
    Serial.print(reading[GroveDht22.TEMPERATURE_TENTHS_CELSIUS]);
    Serial.println(" tenths of a degree");
}
```

[`SupabaseGroveTemperatures`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/supabase/publisher/SupabaseGroveTemperatures.java) reads three Grove temperature sensors on this shield
once a minute and publishes them to Supabase. See [Grove](../../third-parties/grove-system) for the sensor drivers.

### Arduino 9 Axis Motion Shield

<img src="../../images/shields/shield-nine-axis.png" alt="Arduino 9 Axis Motion Shield" width="280">

The shield's Bosch BNO055 fuses its accelerometer and gyroscope itself and reports the heading in degrees.
`NineAxisMotionShield` reads it over I2C as plain Java, with no Arduino library. The heading is relative to the direction
the sensor pointed at construction, which suits measuring how far a vehicle has turned. Construction drives D7, the
sensor's reset line, so don't use D7 for anything else:

```java
NineAxisMotionShield imu = new NineAxisMotionShield();
imu.reset();                                      // count the turn from here
while (true) {
    Serial.println(imu.getAngle());               // heading since the reset, whole degrees, clockwise
    Delay.millis(200);
}
```

[`NineAxisMotionShieldSerial`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/imu/NineAxisMotionShieldSerial.java) prints heading, yaw rate and acceleration readings.

### LCD Keypad Shield

<img src="../../images/shields/shield-lcd.png" alt="LCD Keypad Shield" width="280">

A 16 × 2 character LCD with five buttons read through one analog pin (A0). `LcdKeypadShield` needs no extra library:
the LCD uses D4-D9 and its backlight D10.

```java
LcdKeypadShield lcd = new LcdKeypadShield();
lcd.print("Hello, Juno");

while (true) {
    if (lcd.readButton() == LcdKeypadShield.SELECT) {
        lcd.setCursor(0, 1);
        lcd.print("SELECT pressed");
    }
    Delay.millis(100);
}
```

[`LcdKeypadDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lcd/LcdKeypadDemo.java) shows each button press, and [`Pomodoro`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/pomodoro/Pomodoro.java)
is a Pomodoro timer.

### JoyStick Shield V1.A

<img src="../../images/shields/shield-joystick.png" alt="JoyStick Shield V1.A" width="280">

A two-axis analog thumbstick on A0 and A1 that also clicks (K, D8), and six buttons A to F on D2 to D7.
`JoystickShield` needs no extra library; set the shield's `3V3/5V` switch to `5V`.

```java
JoystickShield joystick = new JoystickShield();
Button buttonA = joystick.getButtonA();

while (true) {
    if (buttonA.wasPressed()) {
        Serial.println("Button A pressed");
    }
    Delay.millis(20);
}
```

[`JoystickShieldDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/joystick/JoystickShieldDemo.java) reports every button and the stick's direction over Serial.

### AZDelivery Data Logger Shield

<img src="../../images/shields/shield-data-logger.png" alt="AZDelivery Data Logger Shield" width="280">

A microSD socket on the UNO's SPI pins (chip select D10, MOSI D11, MISO D12, SCK D13), plus a DS1307 real-time clock
that Juno does not drive. Format the card as FAT16 or FAT32. Keep the network's credentials on the card rather than
in the source: put `wifi.ssid` and `wifi.password` in `application.properties` at the card's root, then:

```java
SdCard sd = new DataLoggerShield().getSdCard();
Wifi wifi = MCU.getWifi();

if (sd.begin()) {
    try (InputStream file = sd.open("application.properties")) {
        if (file != null) {
            Properties properties = new Properties();
            properties.load(file);
            wifi.begin(properties.getProperty("wifi.ssid"), properties.getProperty("wifi.password"));
        }
    }
}
```

[`WifiStatusSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/WifiStatusSD.java) joins the network this way and prints its status;
[`SdFileOperations`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/sd/SdFileOperations.java) exercises every `SdCard` file operation.
[`UnoR4HttpServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/UnoR4HttpServerSD.java) joins the network the same way and serves HTTP on port 80;
the built-in LED shares D13 with the shield's SPI clock, so it uses the LED matrix as its LED.

### Arduino USB Host Shield

<img src="../../images/shields/shield-usb-host.png" alt="Arduino USB Host Shield" width="280">

The Arduino USB Host Shield adds a MAX3421E USB host controller and a USB-A socket. `UsbHostShield` drives one
full- or low-speed device over SPI, using D10 for chip select and polling D9 for the interrupt state. The shield can
drive a CP210x USB serial bridge, an RPLIDAR A2 or a TI-84 Plus CE calculator.

```java
UsbHostShield usb = new UsbHostShield();
if (usb.begin() && usb.attach()) {
    Serial.println(usb.productId());
}
```

[`UsbHostRplidarA2Scan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/UsbHostRplidarA2Scan.java)
connects an RPLIDAR A2 through a CP210x bridge and prints one scan summary every ten revolutions;
[`UsbHostRplidarA2Web`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/UsbHostRplidarA2Web.java)
serves the scans as a live map in a web browser. See the
[Arduino USB Host Shield](../../third-parties/arduino-shields/arduino-usb-host-shield) page for control, bulk-transfer
and TI-84 APIs.

### PCA9685 PWM and Servo Shield

<img src="../../images/shields/shield-pwm-servo.png" alt="PCA9685 PWM and Servo Shield" width="280">

The PCA9685 shield provides 16 channels of 12-bit servo PWM over I2C. `PwmServoShield` uses address `0x40` by
default; its green terminal block supplies the servos with 5–6 V, independently of the UNO's 5 V rail.

```java
PwmServoShield shield = new PwmServoShield(MCU.getI2c(), PwmServoShield.ADDRESS_DEFAULT);
shield.write(0, 90);
```

[`PwmServoShieldDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/servo/PwmServoShieldDemo.java)
sweeps servos on several channels. See the [PCA9685 PWM and Servo Shield](../../third-parties/arduino-shields/pca9685-pwm-and-servo-shield)
page for the complete API.

## Build and run

Run `juno:install-deps` once to install the Renesas UNO core and the optional libraries the examples need (`Mouse`,
`ArduinoBLE`, `ESP_SSLClient`, `Servo`, `SdFat`). Then compile and upload an example, for instance the virtual-threads
demo:

```bash
./mvnw -f juno-examples/pom.xml juno:install-deps
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.language.VirtualThreads \
  -Djuno.board=arduino-uno-r4-wifi
```

Open the serial monitor in another terminal:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor \
  -Djuno.board=arduino-uno-r4-wifi
```

The monitor uses 115200 baud by default, matching `Serial.begin(BaudRate.BAUD_115200)`.
