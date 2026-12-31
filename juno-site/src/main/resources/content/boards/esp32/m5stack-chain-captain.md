---
title: "M5Stack Chain Captain"
description: "Board notes for the M5Stack Chain Captain: ESP32-S3, display, buttons, audio, battery and Wi-Fi."
layout: page
---

The M5Stack Chain Captain is an ESP32-S3R8 controller in the M5Stack Chain family. Juno supports its GPIO, USB serial,
Wi-Fi, Bluetooth LE, 240 × 240 display, four buttons (A/B/C and PMIC-managed power), speaker, microphone, battery and
M5Unified internal I²C bus through the usual `MCU` facade.

<img src="../../../images/boards/m5stack-chain-captain.png" alt="M5Stack Chain Captain" width="280">

## Core specification

| Characteristic | M5Stack Chain Captain |
|---|---:|
| Microcontroller | Espressif ESP32-S3R8 |
| CPU architecture | Dual-core 32-bit Xtensa LX7 |
| CPU clock | 240 MHz |
| Program flash | 16 MB |
| PSRAM | 8 MB |
| Display | 240 × 240 JD9853A color LCD |
| Built-in hardware | A/B/C/power buttons, speaker, microphone, BMI270 IMU, RTC, IR and 800 mAh battery |
| Arduino board option | `M5ChainCaptain` |
| Arduino CLI FQBN | `m5stack:esp32:m5stack_chain_captain` |
| Juno board id | `m5stack-chain-captain` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|---|---|---|
| `Gpio`, `DigitalOutput` | ✓ | `MCU.getGpio()` resolves the board pin names. |  |
| `Delay`, `Serial` | ✓ | `Serial` over the native USB port. | [`SerialCounter`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/serial/SerialCounter.java), [`SerialBlink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/serial/SerialBlink.java) |
| Classes, interfaces and inheritance | ✓ |  | [`Inheritance`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Inheritance.java), [`Interfaces`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Interfaces.java) |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ |  |  |
| Wi-Fi station and access point | ✓ | `MCU.getWifi()`; credentials can come from the secret store. | [`ChainCaptainWifiScan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainWifiScan.java), [`SecretWifiStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretWifiStatus.java) |
| Secret store | ✓ | `wifi.ssid`, `wifi.password` and other secrets, provisioned with `juno:secret`. | [`SecretStoreCheck`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretStoreCheck.java) |
| SNTP clock (`LocalDateTime.now()`) and RTC | ✓ | UTC over SNTP once Wi-Fi is up; `MCU.getRtc()` keeps the time while the board is off. | [`ChainCaptainRtc`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainRtc.java) |
| `java.net.http` (HTTP and HTTPS) | ✓ | HTTPS with Mozilla's roots, or a CA the program trusts through an `SSLContext`. | [`JdkHttpRequests`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpRequests.java), [`JdkHttpsRequests`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpsRequests.java) |
| `HttpServer` / `HttpsServer` (HTTP and HTTPS) | ✓ | The JDK `com.sun.net.httpserver` API on the station address. | [`TicTacToeWebGame`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/tictactoe/TicTacToeWebGame.java) |
| TCP and UDP sockets | ✓ | Network sockets use the built-in Wi-Fi radio. | [`ChainCaptainSocketEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/ChainCaptainSocketEcho.java), [`ChainCaptainSocketDatagramEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/ChainCaptainSocketDatagramEcho.java) |
| Email over TLS | ✓ | POP3 and SMTP over implicit TLS. |  |
| Bluetooth LE | ✓ | Scanning and advertising through NimBLE; drives Mould King 4.0 modules. | [`ChainCaptainBleScan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainBleScan.java), [`ChainCaptainMouldKing`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/mouldking/ChainCaptainMouldKing.java) |
| Display | ✓ | 240 × 240 RGB565 through `MCU.getDisplay()`. |  |
| Buttons and speaker | ✓ | PREV, OK and NEXT buttons; `MCU.getAudio()`: `tone`, `setVolume`, `stop`. | [`ChainCaptainButtonsSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainButtonsSpeaker.java) |
| Microphone | ✓ | `MCU.getMicrophones()[0]` records into caller-owned buffers; it shares one codec with the speaker. | [`ChainCaptainVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainVoiceRecorder.java) |
| IMU | ✓ | BMI270 through `MCU.getAccelerometer()` and `MCU.getGyroscope()`. | [`ChainCaptainImu`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainImu.java) |
| Battery | ✓ | `MCU.getBattery()`: level, voltage and charging state. | [`ChainCaptainBattery`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainBattery.java) |
| PSRAM (`ExternalMemory`) | ✓ | 8 MB of PSRAM for byte buffers and external arrays. | [`ExternalMemoryPayload`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/memory/ExternalMemoryPayload.java), [`ExternalMemoryArrays`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/memory/ExternalMemoryArrays.java) |
| Over-the-air updates | ✓ | `MCU.getOta()` writes a new image into the inactive slot; the bootloader rolls back unless it calls `confirm()`. | [`OtaFirmwareUpdate`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/ota/OtaFirmwareUpdate.java), [`OtaRollbackDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/ota/OtaRollbackDemo.java) |
| `@Watchdog` | ✓ | ESP32-S3 task watchdog; the timeout is rounded up to whole seconds. |  |
| USB HID and Bluetooth LE HID | ✓ | `MCU.getMouse()` over TinyUSB and `MCU.getBluetoothKeyboard()` over NimBLE. |  |
| UUIDs and double-precision math | ✓ | Hardware random UUIDs and the Xtensa double-precision math implementation. | [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Virtual threads and structured concurrency | ✓ | Virtual threads, structured task scopes and scoped values run on the dual-carrier scheduler. | [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java), [`StructuredConcurrency`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/StructuredConcurrency.java), [`ScopedValuesPrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/ScopedValuesPrecision.java) |
| On-board AI models | ✓ | JLM1 language model and JDM1 decision models. | [`LanguageModelSerialChat`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/lm/LanguageModelSerialChat.java), [`ConnectFourWebGame`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/ai/dm/connectfour/ConnectFourWebGame.java) |

## Product documentation

The board details and pin map are maintained in [M5Stack's Chain Captain documentation](https://docs.m5stack.com/en/chain/Chain_Captain).
