---
title: "LILYGO T-Display-S3"
description: "Board notes for the LILYGO T-Display-S3 and what Juno supports on it: its 320 × 170 color display, its two buttons, Wi-Fi and the ESP32-S3 runtime."
layout: page
---

The LILYGO T-Display-S3 is an Espressif ESP32-S3 board with a 1.9" color display and two push buttons on the front.
Its CPU is an Xtensa LX7, so Juno compiles for it with the same Xtensa backend as the Nano ESP32 and the M5Stack
Cardputer, and builds it with Espressif's `esp32:esp32` Arduino core. The `MCU` facade is the entry point for its
peripherals.

<img src="../../../images/boards/lilygo-t-display-s3.png" alt="LILYGO T-Display-S3" width="160">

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

## Product documentation

The board details and pin map are maintained in [LILYGO's T-Display-S3 repository](https://github.com/Xinyuan-LilyGO/T-Display-S3).
