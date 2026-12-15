---
title: "LILYGO T-Display-S3"
description: "Board notes for the LILYGO T-Display-S3 and what Juno supports on it: its 320 × 170 color display, its two buttons, Wi-Fi and the ESP32-S3 runtime."
layout: page
---

The LILYGO T-Display-S3 is an Espressif ESP32-S3 board with a 1.9" color display and two push buttons on the front.
Its CPU is an Xtensa LX7, so Juno compiles for it with the same Xtensa backend as the Nano ESP32 and the M5Stack
Cardputer, and builds it with Espressif's `esp32:esp32` Arduino core. The `MCU` facade is the entry point for its
peripherals.

<img src="../../images/boards/lilygo-t-display-s3.png" alt="LILYGO T-Display-S3" width="160">

## Core specification

| Characteristic | LILYGO T-Display-S3 |
|---|---:|
| Microcontroller | Espressif ESP32-S3 |
| CPU architecture | Dual-core 32-bit Xtensa LX7 |
| CPU clock | 240 MHz |
| Program flash | 16 MB |
| SRAM | 512 kB |
| PSRAM | 8 MB (octal) |
| Logic and operating voltage | 3.3 V |
| USB connector | USB-C (native USB) |
| Display | 1.9" 320 × 170 ST7789 color display, 8-bit parallel bus |
| Buttons | BOOT (GPIO0) and KEY (GPIO14) |
| Arduino CLI FQBN | `esp32:esp32:lilygo_t_display_s3` |
| Juno board id | `lilygo-t-display-s3` |

## What Juno supports

The display, the buttons and `Serial` have been run on the board. The other rows build through the same ESP32 runtime
as the Nano ESP32 and the ESP32-CAM but have not yet been run on a T-Display-S3.

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| Display | ✓ | 320 × 170 RGB565 in landscape through `MCU.getDisplay()`; it starts on first use. | [`Runner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/runner/Runner.java) |
| Buttons | ✓ | `MCU.getButtons()`: BOOT, then KEY, polled without allocation. | [`Runner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/runner/Runner.java) |
| `Gpio`, `DigitalOutput`, `Delay`, `Serial` | ✓ | GPIO numbers are the ESP32-S3's own; `Serial` runs over the native USB port at 115200 baud. | |
| Classes, interfaces and inheritance | ✓ | | [`Inheritance`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Inheritance.java), [`Interfaces`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Interfaces.java) |
| `BigInteger`, `BigDecimal`, double-precision math, UUIDs | ✓ | Not yet run on the board. | |
| Wi-Fi station and access point, SNTP clock | ✓ | `MCU.getWifi()`; not yet run on the board. | |
| `java.net.http`, `HttpServer` / `HttpsServer`, email over TLS | ✓ | HTTPS checks Mozilla's root certificates; not yet run on the board. | |
| Bluetooth LE and Powered Up | ✓ | Not yet run on the board. | |
| `@Watchdog` | ✓ | ESP32-S3 task watchdog; not yet run on the board. | |
| Virtual threads and structured concurrency | ✓ | Dual-carrier scheduler; not yet run on the board. | |
| External-memory byte buffers | ✓ | The static `ExternalMemory` API; Java objects and stacks never live in PSRAM. Not yet run on the board. | |
| Primitive arrays in PSRAM | ✓ | `ExternalMemory.newByteArray`, `newShortArray` and `newIntArray` return ordinary, pinned Java arrays backed by the 8 MB PSRAM. Not yet run on the board. | `ExternalMemoryArrays` |
| USB HID mouse | ✓ | Uses the ESP32-S3's native USB HID support; not yet run on the board. | |
| SD card | — | The board has no microSD socket. | |

## Features

### Display

`MCU.getDisplay()` returns the board's 320 by 170 pixel color display, in landscape with the USB port on the left.
Colors use RGB565 values, with common colors available as constants and `Display.color(red, green, blue)` for custom
colors. The panel powers up and its backlight turns on the first time the program draws, so `begin()` is optional.

```java
Display display = MCU.getDisplay();
display.fillScreen(Display.BLACK);
display.fillRect(8, 8, display.width() - 16, 4, Display.BLUE);
display.setCursor(12, 24);
display.setTextColor(Display.GREEN, Display.BLACK);
display.setTextSize(2);
display.println("Hello, Juno!");
```

Juno drives the ST7789 over the ESP32-S3's 8-bit parallel bus with the LovyanGFX classes the M5GFX library ships, the
library the Cardputer already uses, so no extra display library or `User_Setup.h` is needed. Applications can receive
a mock `Display` in desktop unit tests.

### Buttons

`MCU.getButtons()` returns the board's two buttons as an array of `Button`, created once: BOOT (GPIO0) first, then
KEY (GPIO14). `isPressed()` answers whether a button is held down now; `wasPressed()` answers whether it went down
since that method last asked, so a program reacts once per press however long the button is held.

```java
Button[] buttons = MCU.getButtons();
while (true) {
    for (Button button : buttons) {
        if (button.wasPressed()) {
            Serial.println("Pressed");
        }
    }
    Delay.millis(10);
}
```

Every call returns the same array, and polling allocates nothing. A Grove Dual Button hands out the same `Button`
interface through `getButton1()` and `getButton2()`, so code written against `Button` runs with either. Holding BOOT
while the board resets enters the ESP32-S3's download mode, so press it only once the program is running.

### Juno Run

[`Runner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/runner/Runner.java)
is an endless runner written for this board: a small robot runs across the desert and jumps over rows of one, two or
three crates, a stone pillar and a taller one, and low-flying drones while near and far clouds drift past slower than
the ground, in parallax. Either button jumps: a tap gives a short hop over a crate, and holding the button longer jumps
higher, up to a full jump over the tall pillar. The speed rises with the score, and the frame rate shows at the top right. It is
organized as
[model, views and a router](../../api/utils/mvc): a `ButtonViewRouter` hands each press to the splash, title, mode,
play, pause or game-over screen, and the screens draw through one shared set of renderers. The machine player lives
apart in the `ai` package, which reads the game's model; the game never depends on it. Every object is created at startup, so
the 40-frames-per-second loop allocates nothing.

## Build and run

Run `juno:install-deps` once to install the Espressif ESP32 board package and the M5GFX library along with the other
supported board cores and libraries. Then compile and upload the game:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.usecases.ai.dm.runner.Runner \
  -Djuno.board=lilygo-t-display-s3 \
  -Djuno.dm.model=src/main/resources/ai/dm/RUNNER.JEV
```

`-Djuno.dm.model` links the machine player into the firmware: before each run, KEY switches between HUMAN and
MACHINE and BOOT starts it. In a machine run BOOT pauses: KEY then chooses CONTINUE or TITLE and BOOT confirms.
Left alone for 15 seconds, the title replays the splash's four parts of the day; a press skips it.
MACHINE is a [JEV1 decision model](../../api/ai/jev) that sees the robot's phase
(on the ground, how high it has climbed, or falling), the next obstacle's kind, and how many frames until it arrives
or, while climbing, until it has passed; it answers each frame whether the button is down, so it hops over crates and
holds on for the pillars. It was trained against an oracle that plays copies of the real game ahead and keeps the
least effort that still survives. The training (`RunnerJevTraining`, `RunnerOracle`) sits in the `ai` package of the
example's test sources; `RunnerMachinePlayerTest` checks that the tracked `RUNNER.JEV` is reproducible and
survives long runs at every speed.

The board's native USB reports only Espressif's vendor ID, which Arduino CLI lists as a generic
`esp32:esp32:esp32_family` device; the plugin recognizes it by that ID, so it is found without `-Djuno.port`.

Open the serial monitor in another terminal:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor \
  -Djuno.board=lilygo-t-display-s3
```

The monitor uses 115200 baud by default, matching `Serial.begin(BaudRate.BAUD_115200)`.
