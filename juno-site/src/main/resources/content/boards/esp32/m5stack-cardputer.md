---
title: "M5Stack Cardputer"
description: "Board notes for the M5Stack Cardputer and what Juno supports on it: display, keyboard, speaker, battery, microSD, Wi-Fi, USB HID and a Bluetooth keyboard."
layout: page
---

The M5Stack Cardputer is a pocket computer built around an Espressif ESP32-S3, with its own keyboard,
color display, speaker, microSD slot and battery. Its CPU is an Xtensa LX7, so Juno compiles for it
with the same Xtensa backend as the Nano ESP32. The `MCU` facade is the entry
point for its peripherals.

<img src="../../../images/boards/m5stack-cardputer.png" alt="M5Stack Cardputer" width="280">

## Core specification

| Characteristic | M5Stack Cardputer |
|---|---:|
| Microcontroller | Espressif ESP32-S3 |
| CPU architecture | Dual-core 32-bit Xtensa LX7 |
| CPU clock | 240 MHz |
| Program flash | 8 MB |
| SRAM | 512 kB |
| Logic and operating voltage | 3.3 V |
| USB connector | USB-C (native USB) |
| Display | 240 × 135 pixel color |
| Built-in hardware | Keyboard, speaker, microSD slot, battery |
| Arduino CLI FQBN | `m5stack:esp32:m5stack_cardputer` |
| Juno board id | `m5stack-cardputer` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput` | ✓ | `MCU.getGpio()` resolves portable `D*`/`A*` names and documented `G*`/`GPIO*` aliases; invalid names raise `IllegalArgumentException`. | |
| `Delay`, `Serial` | ✓ | `Serial` over the native USB port, at 115200 baud. | |
| Classes, interfaces and inheritance | ✓ | | [`Inheritance`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Inheritance.java), [`Interfaces`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Interfaces.java) |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ | | |
| `SdCard` | ✓ | Built-in microSD slot through `MCU.getSdCard()`. | [`M5CardputerSd`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/sd/M5CardputerSd.java) |
| Wi-Fi station and access point | ✓ | `MCU.getWifi()`; credentials can come from the microSD card. | [`M5CardputerWifi`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/M5CardputerWifi.java), [`M5CardputerWifiStatusSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/M5CardputerWifiStatusSD.java) |
| SNTP clock (`LocalDateTime.now()`) | ✓ | UTC over SNTP, once Wi-Fi is up; the server can be set on the card with `sntp.host` and `sntp.port`. | [`M5CardputerSntpTime`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/udp/M5CardputerSntpTime.java) |
| `java.net.http` (HTTP and HTTPS) | ✓ | HTTPS with Mozilla's roots, or a CA the program trusts through an `SSLContext`. | [`MailboxCardputer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/mailbox/client/MailboxCardputer.java) |
| `HttpServer` / `HttpsServer` (HTTP and HTTPS) | ✓ | The JDK `com.sun.net.httpserver` API on the station address; HTTPS loads `server.crt` and `server.key` from the microSD card through an `SSLContext`. | [`CardputerHttpServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/CardputerHttpServerSD.java), [`CardputerHttpsServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/CardputerHttpsServerSD.java) |
| Email over TLS | ✓ | POP3 over implicit TLS and SMTP over implicit TLS. | [`M5CardputerPop3InboxSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/M5CardputerPop3InboxSD.java), [`M5CardputerSmtpSendTlsSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/M5CardputerSmtpSendTlsSD.java) |
| TCP and UDP sockets | ✓ | Network sockets use the built-in Wi-Fi radio. | [`M5SocketEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/M5SocketEcho.java), [`M5SocketDatagramEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/M5SocketDatagramEcho.java) |
| Bluetooth LE and Powered Up | ✓ | Connects to LEGO Powered Up hubs through NimBLE. | [`M5CardputerPoweredUpHubHello`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/lego/poweredup/M5CardputerPoweredUpHubHello.java), [`M5CardputerMotorEncoders`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/lego/poweredup/M5CardputerMotorEncoders.java) |
| Display | ✓ | 240 × 135 RGB565 through `MCU.getDisplay()`. | [`M5CardputerDisplay`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/M5CardputerDisplay.java) |
| Keyboard | ✓ | `MCU.getKeyboard()`, polled without allocation. | [`M5CardputerKeyboard`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/keyboard/M5CardputerKeyboard.java) |
| Speaker | ✓ | `MCU.getAudio()`: `tone`, `setVolume`, `stop`. | No dedicated Cardputer example yet |
| `@Watchdog` | ✓ | ESP32-S3 task watchdog; the timeout is rounded up to whole seconds. | |
| Battery | ✓ | `MCU.getBattery()`: estimated level and voltage. | [`M5CardputerBatteryLevel`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/battery/M5CardputerBatteryLevel.java) |
| USB HID mouse | ✓ | `MCU.getMouse()` through TinyUSB; shares the USB port with `Serial`. | [`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) |
| Bluetooth LE HID keyboard | ✓ | `MCU.getBluetoothKeyboard()`: pairs with a laptop as a wireless keyboard through the core's NimBLE HID service. | [`CardputerSlideClicker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/CardputerSlideClicker.java) |
| UUIDs and double-precision math | ✓ | Hardware random UUIDs and the Xtensa double-precision math implementation. | [`UuidValues`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/UuidValues.java), [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Virtual threads and structured concurrency | ✓ | Virtual threads, structured task scopes and scoped values run on the dual-carrier scheduler. | [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java), [`StructuredConcurrency`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/StructuredConcurrency.java), [`ScopedValuesPrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/ScopedValuesPrecision.java) |

## Product documentation

The board details and pin map are maintained in [M5Stack's Cardputer documentation](https://docs.m5stack.com/en/core/Cardputer).
