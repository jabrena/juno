---
title: "Arduino UNO Q"
description: "Board notes for the Arduino UNO Q (STM32U585, Zephyr core) and what Juno supports on it."
layout: page
---

The UNO Q combines two processors on one UNO-form-factor board. A Qualcomm Dragonwing QRB2210 runs Debian Linux, and an
STM32U585 runs Arduino sketches under Zephyr for real-time I/O. Juno compiles for the STM32 with its Thumb-2 backend; it
does not run programs on the Linux processor. The `MCU` facade is the entry point for the board's peripherals.

Support for this board is being brought back in stages. The language, threads and local hardware work today. Networking
does not yet: the board's Wi-Fi and Bluetooth belong to the Linux side, and Juno does not reach them for now.
[Issue #703](https://github.com/jabrena/juno/issues/703) tracks the remaining work.

<img src="../../../images/boards/arduino-uno-q.png" alt="Arduino UNO Q" width="280">

## Core specification

| Characteristic | Linux side | Real-time side used by Juno |
|---|---|---|
| Processor | Qualcomm Dragonwing QRB2210 | STMicroelectronics STM32U585AIGT6 |
| CPU architecture | Quad-core Arm Cortex-A53 | 32-bit Arm Cortex-M33 with floating-point unit |
| Maximum CPU clock | 2.0 GHz | 160 MHz |
| Operating system | Debian Linux | Zephyr RTOS |
| Memory | 2 GB or 4 GB LPDDR4 | 786 kB SRAM, 256 kB of it for the sketch |
| Non-volatile storage | 16 GB or 32 GB eMMC | 2 MB flash, 768 kB of it for the sketch |
| Wireless | Dual-band Wi-Fi 5 and Bluetooth 5.1 | None of its own |
| Arduino CLI FQBN | Not applicable | `arduino:zephyr:unoq:link_mode=static` |
| Juno board id | Not applicable | `arduino-uno-q` |

## What Juno supports

| Feature | Status | Notes | Checked on |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput`, `Delay`, `Clock`, `Serial` | ✓ | `D0`–`D13` and `A0`–`A5` through `MCU.getGpio()`. | The board |
| Virtual threads, `synchronized` | ✓ | One carrier with 1 ms time slices; a loop that never yields is still preempted. See [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java). | The board |
| Double-precision `java.lang.Math` | ✓ | | The board |
| `UUID.randomUUID()` | ✓ | Zephyr's cryptographic random service. | The board |
| `BoardMemory` flash and arena figures | ✓ | | The board |
| Onboard LED matrix | ✓ | 13 × 8 through `MCU.getDisplay()`, a monochrome `Display`; the UNO R4 WiFi's is 12 × 8. | The board |
| Locks, `StructuredTaskScope`, `ScopedValue` | ✓ | | The build |
| `BigInteger`, `BigDecimal`, `MathContext`, JSON | ✓ | | The build |
| `SdCard` | ✓ | On a shield's microSD slot. | The board |
| TFT Touch Shield | ✓ | Draws through Zephyr's raw GPIO port API; touch works too. | The board |
| Wi-Fi, `java.net.http`, HTTP server, UDP, email | — | Planned, through the Linux side. | |
| Bluetooth LE | — | Planned, through the Linux side. | |
| `SecretStore` | — | The board has no store Juno can use. | |
| USB HID mouse | — | The Zephyr core has no `HID.h`. | |
| `@Watchdog` | — | The Zephyr firmware does not enable its watchdog subsystem. | |
| LLVM backend | — | Planned. Use the default assembly backend. | |

"The build" means the program compiles and links with the real Arduino core but has not been run on the board. A program
that uses a feature marked — fails to compile, with a message that names the board and the missing capability.

## Memory

The sketch gets 256 kB of RAM. The arena is 64 KB by default, and `juno.Xmx` can raise it to 226928 bytes.

Juno links the sketch statically, so its code runs from flash. The Zephyr core's own default, dynamic linking, copies the
code into the same 256 kB of RAM. Static linking leaves more of it for your program: `VirtualThreads` needs 23 kB of RAM
with an 8 KB arena, against 55 kB when linked dynamically.

## Draw on the LED matrix

`MCU.getDisplay()` returns the matrix as a `Display`: draw into it, then `flush` sends the frame to the LEDs.

```java
Display display = MCU.getDisplay();

for (int column = 0; column < display.width(); column++) {
    display.fillScreen(Display.BLACK);
    display.fillRect(column, 0, 1, display.height(), Display.WHITE);
    display.flush();
    Delay.millis(100);
}
```

## Build and run

Install the Zephyr core and the `Arduino_RouterBridge` library once. Every UNO Q program needs both, even one that uses
no network. Juno is checked with version 1.1.0 of the core:

```bash
arduino-cli core install arduino:zephyr@1.1.0
arduino-cli lib install Arduino_RouterBridge
```

Then compile and upload an example:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.language.VirtualThreads \
  -Djuno.board=arduino-uno-q -Djuno.port=<PORT>
```

`VirtualThreads` prints its result once, as soon as it starts, so open the monitor in another terminal **before** you
upload. The upload does not use the serial port, so the monitor can stay open:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-q -Djuno.port=<PORT>
```

The Linux side keeps serial output that nobody has read. If the monitor starts with lines from the previous program, wait
for them to finish or restart the monitor.
