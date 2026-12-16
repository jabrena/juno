# JUno: Java for Arduino

JUno `/ˈxu.no/` is an ahead-of-time compiler for running a practical subset of Java for Microcontrollers. It keeps `javac` as the Java frontend, performs
closed-world linking on the development machine, and emits Assembly.

[![CI Builds](https://github.com/jabrena/juno/actions/workflows/maven.yaml/badge.svg)](https://github.com/jabrena/juno/actions/workflows/maven.yaml)

![](./juno-site/src/main/resources/public/images/juno.png)

## Motivation

Traditionally, Java programs require a JVM to run. However, in memory-constrained environments, running Java programs inside a JVM can be difficult. Juno enables developers to create small Java programs for microcontrollers such as Arduino.

## Boards supported

### Arduino Portenta family

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Arduino Portenta H7</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/arduino-portenta-h7.png" alt="Arduino Portenta H7">
    </td>
    <td width="50%"></td>
  </tr>
</table>

#### Arduino Portenta carriers supported

<table>
  <thead>
    <tr>
      <th>Carrier</th>
      <th>Image</th>
      <th>Supported features</th>
    </tr>
  </thead>
  <tbody>
  <tr>
    <td><strong>Arduino Portenta Hat Carrier</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/portenta-hat-carrier.png" alt="Arduino Portenta Hat Carrier" width="220"></td>
    <td>Raspberry Pi 40-pin header for HATs, with its SPI bus on <code>MCU.getSpi()</code> and its pins named by <code>PortentaHatCarrier</code>; the carrier's own microSD slot on SDMMC, read with <code>SdCard</code>.</td>
  </tr>
  </tbody>
</table>

#### Portenta HATs supported

<table>
  <thead>
    <tr>
      <th>HAT</th>
      <th>Image</th>
      <th>Supported features</th>
    </tr>
  </thead>
  <tbody>
  <tr>
    <td><strong>MHS-3.5 TFT touch HAT</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/hats/hat-mhs35.png" alt="MHS-3.5 TFT touch HAT" width="220"></td>
    <td>480x320 ILI9486 display with resistive XPT2046 touch, driven through <code>Mhs35TftDisplay</code> on the Hat Carrier's header.</td>
  </tr>
  <tr>
    <td><strong>Grove Base Hat for Raspberry Pi</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/hats/hat-grove.png" alt="Grove Base Hat for Raspberry Pi" width="220"></td>
    <td>Grove digital sockets D5, D16, D22, D24, D26 and PWM, plus the I2C bus (<code>Wire2</code>) and UART (<code>Serial3</code>) behind its I2C and UART sockets, through <code>GroveBaseHat</code> on the Hat Carrier's header.</td>
  </tr>
  </tbody>
</table>

### LILYGO boards supported

<table>
  <tr>
    <td align="center" width="50%">
      <strong>LILYGO T-Display-S3</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/lilygo-t-display-s3-landscape.png" alt="LILYGO T-Display-S3">
    </td>
    <td width="50%"></td>
  </tr>
</table>

### Arduino Nano Family

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Arduino Nano ESP32</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/arduino-nano-esp32.png" alt="Arduino Nano ESP32">
    </td>
    <td width="50%"></td>
  </tr>
</table>

#### Arduino Nano shields supported

<table>
  <thead>
    <tr>
      <th>Shield</th>
      <th>Image</th>
      <th>Supported features</th>
    </tr>
  </thead>
  <tbody>
  <tr>
    <td><strong>Arduino Nano Connector Carrier</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-nano-connector-carrier.png" alt="Arduino Nano Connector Carrier" width="220"></td>
    <td>Passive carrier for the Arduino Nano ESP32: microSD card slot on SPI, four Grove sockets, and one Qwiic connector.</td>
  </tr>
  </tbody>
</table>

### Vision boards supported

<table>
  <tr>
    <td align="center" width="50%">
      <strong>AI Thinker ESP32-CAM</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/ai-thinker-esp32-cam.jpg" alt="AI Thinker ESP32-CAM">
    </td>
    <td width="50%"></td>
  </tr>
</table>

### M5Stack boards supported

<table>
  <tr>
    <td align="center" width="50%">
      <strong>M5Stack Cardputer Adv</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/m5stack-cardputer.png" alt="M5Stack Cardputer">
    </td>
    <td align="center" width="50%">
      <strong>M5Stack Chain Captain</strong><br>
      <a href="https://docs.m5stack.com/en/chain/Chain_Captain">
        <img src="./juno-site/src/main/resources/public/images/boards/m5stack-chain-captain.png" alt="M5Stack Chain Captain" width="280">
      </a><br>
      ESP32-S3, 240x240 display, four buttons, microphone and audio
    </td>
  </tr>
</table>

### Raspberry Pi boards supported

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Raspberry Pi Pico 2 W</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/raspberry-pico2-wifi.png" alt="Raspberry Pi Pico 2 W">
    </td>
    <td width="50%"></td>
  </tr>
</table>

#### Raspberry Pi Pico shields supported

<table>
  <thead>
    <tr>
      <th>Shield</th>
      <th>Image</th>
      <th>Supported features</th>
    </tr>
  </thead>
  <tbody>
  <tr>
    <td><strong>Grove Shield for Pi Pico</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-grove-pico.png" alt="Grove Shield for Pi Pico" width="220"></td>
    <td>Grove digital, analog, I2C, UART, and SPI connectors.</td>
  </tr>
  </tbody>
</table>

### Arduino Uno Family

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Arduino UNO R4 WiFi</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/arduino-uno-r4-wifi.png" alt="Arduino UNO R4 WiFi">
    </td>
    <td align="center" width="50%">
      <strong>Arduino UNO R3</strong><br>
      <img src="./juno-site/src/main/resources/public/images/boards/arduino-uno-r3.png" alt="Arduino UNO R3">
    </td>
  </tr>
</table>

#### Arduino Uno shields supported

<table>
  <thead>
    <tr>
      <th>Shield</th>
      <th>Image</th>
      <th>Supported features</th>
    </tr>
  </thead>
  <tbody>
  <tr>
    <td><strong>LCD Keypad Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-lcd.png" alt="LCD Keypad Shield" width="220"></td>
    <td>16x2 HD44780 character display, five-button keypad, and controllable backlight.</td>
  </tr>
  <tr>
    <td><strong>JoyStick Shield V1.A</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-joystick.png" alt="JoyStick Shield V1.A" width="220"></td>
    <td>Two-axis analog thumbstick with push click (K), and six buttons A to F with press detection.</td>
  </tr>
  <tr>
    <td><strong>ELEGOO 2.8-inch TFT Touch Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-tft.png" alt="ELEGOO 2.8-inch TFT Touch Shield" width="220"></td>
    <td>240x320 ILI9341 display, resistive touch input, and an onboard microSD socket.</td>
  </tr>
  <tr>
    <td><strong>Arduino 9 Axis Motion Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-nine-axis.png" alt="Arduino 9 Axis Motion Shield" width="220"></td>
    <td>BNO055 heading, pitch, roll, gyroscope, and calibration data over I2C.</td>
  </tr>
  <tr>
    <td><strong>PCA9685 PWM &amp; Servo Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-pwm-servo.png" alt="PCA9685 PWM and Servo Shield" width="220"></td>
    <td>Sixteen independently controlled 12-bit PWM/servo channels over I2C.</td>
  </tr>
  <tr>
    <td><strong>AZDelivery Data Logger Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-data-logger.png" alt="AZDelivery Data Logger Shield" width="220"></td>
    <td>SPI SD-card access. The shield's real-time clock is not currently exposed.</td>
  </tr>
  <tr>
    <td><strong>Arduino USB Host Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-usb-host.png" alt="Arduino USB Host Shield" width="220"></td>
    <td>MAX3421E USB host over SPI: one full- or low-speed device on the USB-A socket (no hubs), with control and bulk transfers.</td>
  </tr>
  <tr>
    <td><strong>Grove Base Shield</strong></td>
    <td align="center"><img src="./juno-site/src/main/resources/public/images/shields/shield-grove.png" alt="Grove Base Shield" width="220"></td>
    <td>Grove digital, analog, I2C, and UART connectors.</td>
  </tr>
  </tbody>
</table>

## Quick start

Requirements: `Arduino CLI`, `JDK 27+`, `Maven 3.10+`.

Every Juno artifact (`juno-api`, `juno-compiler`, `juno-maven-plugin` and the firmware modules) is compiled with
`maven.compiler.release=27`, so a project that uses them needs Maven running on JDK 27 or newer and must itself compile
with `maven.compiler.release` 27. The plugin's descriptor declares JDK 27 and Maven 3.10.1 as its minimums.

On macOS, install Arduino CLI with [Homebrew](https://brew.sh/) and verify that it is on your `PATH`:

```bash
brew update
brew install arduino-cli
arduino-cli version
```

See Arduino's [installation guide](https://docs.arduino.cc/arduino-cli/installation/) for direct downloads and other options.

```bash
sdk env install
./mvnw clean install
```

### Blink

[`Blink`](juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) runs unmodified on every
supported board. Its built-in LED alternates on and off every 500 ms (one full cycle per second).

```java
package io.github.jabrena.juno.api.hardware.gpio;

import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.gpio.DigitalOutput;
import io.github.jabrena.juno.util.Delay;

public final class Blink {

    public static void main(String[] args) {

        DigitalOutput led = DigitalOutput.of(MCU.getGpio().getBuiltinLed());

        while (true) {
            led.high();
            Delay.millis(500);

            led.low();
            Delay.millis(500);
        }
    }
}
```

The project provides a `Maven plugin` to help the user with the common operations. `juno:flash` generates the sketch, verifies it with `arduino-cli`, and flashes it in one step.
`Blink` has no board restriction, so pick a target with `-Djuno.board`:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-uno-r4-wifi
# -Djuno.board=arduino-uno-r3
# -Djuno.board=lilygo-t-display-s3
# -Djuno.board=arduino-nano-esp32
# -Djuno.board=ai-thinker-esp32-cam
# -Djuno.board=m5stack-cardputer
# -Djuno.board=raspberry-pi-pico-2-w
# -Djuno.board=arduino-portenta-h7
```

Select another supported board with `-Djuno.board`. The plugin auto-detects the port when exactly one matching board is
connected; otherwise, specify it with `-Djuno.port=<PORT>`.

After uploading the program, you could monitor what happen in the board using the following command:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor \
  -Djuno.board=arduino-uno-r4-wifi
```

### AI web examples: JEV and JLM1

[`LanguageModelSecretStoreChat`](juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/lm/LanguageModelSecretStoreChat.java)
runs JLM1, a small language model that answers questions about Juno, on the board itself. It loads `JUNO.BIN`,
which the build links into the firmware with `-Djuno.lm.model`, into external model memory, joins Wi-Fi with the credentials in the board's Secret Store, and serves a
chat page with the JDK's `HttpServer`. The answer streams back one character at a time as the model generates it. Its
`main`, condensed (the example also checks the credentials, waits for the connection and prints its address):

```java
public static void main(String[] args) throws IOException {
    Serial.begin(BaudRate.BAUD_115200);
    Delay.millis(2000);
    Serial.println(LanguageModelStatus.describe(MCU.getLanguageModel().begin()));

    Wifi wifi = MCU.getWifi();
    SecretStore secrets = MCU.getSecretStore();
    wifi.begin(secrets.getString("wifi.ssid"), secrets.getString("wifi.password"));

    HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
    LanguageModelWebChat.register(server);
    server.start();
}
```

Store the Wi-Fi credentials once (`juno:secret` asks for each value at a hidden prompt), then flash the example and
watch for the address it prints. The same Secret Store-only Wi-Fi setup works on the Nano ESP32, AI Thinker ESP32-CAM
and Portenta H7; these web examples do not use an SD card:

```bash
./mvnw -f juno-examples/pom.xml juno:secret -Djuno.board=arduino-portenta-h7 -Djuno.secret.key=wifi.ssid
./mvnw -f juno-examples/pom.xml juno:secret -Djuno.board=arduino-portenta-h7 -Djuno.secret.key=wifi.password
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.usecases.ai.lm.LanguageModelSecretStoreChat \
  -Djuno.board=arduino-portenta-h7 \
  -Djuno.lm.model=src/main/resources/ai/lm/JUNO.BIN
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-portenta-h7
# JLM1: open http://<address>
```

Open that address in a browser, or ask through the API:

```bash
curl -X POST --data 'What is Juno?' http://<address>/api/chat
# Juno compiles Java programs into firmware for microcontrollers.
```

The model is a 96 × 4 × 256 character-level transformer (366,528 parameters, 382 KB), trained in pure Java by
[`juno-lm`](juno-ai/juno-lm) and run by an engine written in Java.

The JEV decision-model examples use the same pattern with `TIC_TAC_TOE.JEV` or `CONNECT_FOUR.JEV`.

## Maven plugin

The `juno` Maven plugin provides these goals. The commands below run them from the examples module;
add `-Djuno.main=<fully-qualified-class-name>` and `-Djuno.board=<id>` when the entry point has no single-board
`@Board` declaration.

<table>
  <thead>
    <tr>
      <th>Goal</th>
      <th>Purpose</th>
      <th>Command</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td><code>juno:boards</code></td>
      <td>Lists the boards and serial ports detected by Arduino CLI without touching a board.</td>
      <td><code>./mvnw -f juno-examples/pom.xml juno:boards</code></td>
    </tr>
    <tr>
      <td><code>juno:install-deps</code></td>
      <td>Installs the Arduino core and optional libraries required by the examples.</td>
      <td><code>./mvnw -f juno-examples/pom.xml juno:install-deps</code></td>
    </tr>
    <tr>
      <td><code>juno:compile</code></td>
      <td>Generates the assembly, C++ runtime shim, and Arduino sketch wrapper.</td>
      <td><code>./mvnw -f juno-examples/pom.xml compile juno:compile -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi</code></td>
    </tr>
    <tr>
      <td><code>juno:verify</code></td>
      <td>Generates the sketch and compiles it with Arduino CLI without using physical hardware.</td>
      <td><code>./mvnw -f juno-examples/pom.xml compile juno:verify -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi</code></td>
    </tr>
    <tr>
      <td><code>juno:flash</code></td>
      <td>Generates, verifies, and uploads the sketch to the selected or detected board.</td>
      <td><code>./mvnw -f juno-examples/pom.xml compile juno:flash -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi</code></td>
    </tr>
    <tr>
      <td><code>juno:monitor</code></td>
      <td>Opens the serial monitor for the selected or detected board.</td>
      <td><code>./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi</code></td>
    </tr>
  </tbody>
</table>

For example, verify the Grove Temperature and Humidity Sensor Pro monitor for a UNO R3
without uploading it:

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.device.grove.sensors.GroveDht22Monitor \
  -Djuno.board=arduino-uno-r3
```

## Supported Java subset

Juno is an ahead-of-time compiler, not a JVM. It links a program closed-world from `main`, validates every reachable
bytecode, and stops with a diagnostic (method, bytecode offset, unsupported operation) rather than emit code whose
behavior it cannot guarantee. Valid Java is therefore not automatically valid Juno input.

| Area | Supported |
|------|-----------|
| Language core | `main()` / `main(String[])`, static and instance methods, all eight primitive types, control flow and `switch`, fixed-size (also multidimensional) arrays, constant lookup tables kept in flash |
| Objects | classes, inheritance, interfaces, enums, records, lambdas and method references |
| Exceptions | `throw`, `try`/`catch`/`finally`, multi-catch, propagation between methods, try-with-resources |
| Library | `String` and `StringBuilder`, `Math`, `BigInteger`/`BigDecimal`, `LocalDateTime` (SNTP), `UUID`, random numbers |
| Concurrency | virtual threads and the JDK 27 preview `StructuredTaskScope` on one preemptive scheduler (up to four threads including `main`), monitors, `ReentrantLock`, atomics, `ScopedValue` |
| Board services | GPIO, serial, clocks, LED matrix, mouse, Wi-Fi, HTTP/HTTPS, UDP/TCP, SD card, and stacked shields (pin conflicts are rejected at compile time) |

## Maven modules

This is a multi-module Maven build:

- [`juno-api/`](juno-api) — the programming model: the Java-facing hardware API the compiler
  recognizes as intrinsics (`api/`) and the `@Board` annotations used to select a compilation
  target (`annotations/`). This is the only artifact programs compile against.
- [`juno-compiler/`](juno-compiler) — the compiler (`classfile`, `bytecode`, `linker`, `backend`, …),
  which depends on `juno-api`. Builds the executable `juno-compiler/target/juno-compiler-<version>.jar`.
- [`juno-maven-plugin/`](juno-maven-plugin) — Maven goals for generating a sketch (`juno:compile`),
  compiling it with Arduino CLI (`juno:verify`), uploading it (`juno:flash`), and opening the
  serial monitor (`juno:monitor`).
- [`juno-ai/`](juno-ai) — the build-machine AI parent, with independent modules for training and
  running Juno's model formats:
  - [`juno-lm/`](juno-ai/juno-lm) builds and runs JLM1 character-level language models.
  - [`juno-dm/`](juno-ai/juno-dm) trains, quantizes and runs JEV1 decision models.
- [`juno-examples/`](juno-examples) — example Java programs written against `juno-api`, built
  like any other Maven module so they're checked for compile errors on every build. It also tracks the
  models the AI examples link, under `src/main/resources/ai/` (`lm/JUNO.BIN` and the `dm/*.JEV` files).
- [`juno-site/`](juno-site) — the [Roq](https://iamroq.dev)/Quarkus static site generator behind
  the [documentation site](https://jabrena.github.io/juno/). `docs/` is entirely generated from
  Markdown under `juno-site/src/main/resources/content/` — see
  [Documentation site](#documentation-site) below to regenerate it.
- [`juno-third-parties/`](juno-third-parties) — integrations maintained outside the core compiler:
  [`juno-rcx-firmware/`](juno-third-parties/juno-rcx-firmware) generates the independent H8/300
  firmware for the LEGO RCX, and [`juno-pico-secure/`](juno-third-parties/juno-pico-secure) builds
  the Raspberry Pi Pico 2 W TrustZone secure firmware.
- [`coverage-aggregator/`](coverage-aggregator) — collects JaCoCo coverage reports from the modules
  during the coverage profile.

## Architecture

Juno is an ahead-of-time compiler, not a virtual machine. An Arduino board has no JVM, so nothing is
interpreted at run time: the Java program is compiled with `javac` as usual, and Juno then translates the
resulting JVM bytecode into native ARM assembly that the Arduino toolchain builds into the sketch's firmware.
The compiler is *closed-world*: it only sees the classes reachable from `main`, so it can resolve every call
at build time, drop everything unused, and reject anything outside the supported subset before generating a
single instruction. That is also why there is no dynamic class loading, reflection, or general heap.

### From Java to a running board

```text
 Hello.java ──javac──▶ Hello.class ──▶ Juno ──▶ Hello.S + HelloShim.cpp + HelloAsm.ino ──arduino-cli──▶ board
                                       │
                 classfile → bytecode → linker → lowering → optimize → backend
```

1. **Write and compile Java.** Programs use the Juno hardware API and optionally select a board with `@Board`.
   Maven runs `javac`; Juno consumes the resulting `.class` files.
2. **Link and validate.** Juno starts at `main`, keeps only reachable code, converts hardware calls into
   intrinsics, and rejects unsupported bytecode with a precise diagnostic.
3. **Lower and optimize.** Reachable methods become Juno IR, where compiler passes simplify the program and
   report risks such as excessive arena use, recursion, or unsafe array access.
4. **Generate the sketch.** The backend emits native assembly and a small C++ runtime shim. The Maven plugin
   packages them with a minimal `.ino` under `target/juno/<Main>Asm/`.
5. **Build and run.** Arduino CLI compiles the generated sketch for the selected board. Use `juno:verify` to
   compile it, `juno:flash` to flash it, and `juno:monitor` to read its serial output.

## References

- https://dev.java/
- https://docs.oracle.com/javase/specs/jls/se25/html/index.html
- https://docs.oracle.com/en/java/javase/27/docs/api/index.html
- https://github.com/openjdk/jcstress/tree/master/jcstress-samples
- https://openjdk.org/
- https://openjdk.org/groups/conformance/JckAccess/
- https://github.com/openjdk
- https://docs.arduino.cc/hardware/uno-r4-wifi/
- https://docs.arduino.cc/hardware/uno-wifi-rev2/
- https://docs.arduino.cc/hardware/uno-rev3/
- https://docs.arduino.cc/hardware/portenta-h7/
- https://docs.arduino.cc/hardware/nano-esp32/
- https://docs.m5stack.com/en/core/Cardputer-Adv
- https://lejos.sourceforge.io/
- https://lejos.sourceforge.io/ev3/docs/index.html
- https://lejos.sourceforge.io/nxt/nxj/api/index.html
- https://lejos.sourceforge.io/rcx/api/index.html
- https://sourceforge.net/p/lejos/wiki/Sensor%20Framework/
- https://pbrick.info/index.html-p=74.html
- https://tinyvm.sourceforge.net/
- https://sunspotdev.org/
- https://sunspotdev.org/docs/index.html
- https://github.com/WollyMonjac/Tiny-2.1
