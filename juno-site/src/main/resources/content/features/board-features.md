---
title: "Board features"
description: "What each board supports beyond the Java language: Wi-Fi, HTTP and email, Bluetooth, USB, displays, shields and storage."
layout: page
---

Every board runs the same Java subset, but the hardware around the program differs. This page summarises the features
that depend on the board rather than on the language: networking, Bluetooth, USB, displays, storage and shields. For the
language itself, see the [Java subset](../java-subset) page.

## API support

| Juno API or feature | Portenta H7 | Nano ESP32 | M5Stack CoreP4X | M5Stack Cardputer | AI Thinker ESP32-CAM | Raspberry Pi Pico 2 W | UNO Q | UNO R4 WiFi | UNO R3 |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| GPIO and board-context pin resolution | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Explicit external-memory byte buffers (`ExternalMemory`) | ✓ | ✓ | ✓ | — | ✓ | — | — | ✓ | — |
| Primitive arrays in external memory (`ExternalMemory.newShortArray` and friends) | ✓ | ✓ | ✓ | — | — | — | — | — | — |
| Double-precision `Math` functions | ✓ | ✓ | ✓ | ✓ | — | ✓ | ✓ | ✓ | — |
| Threads, `synchronized`, locks, `StructuredTaskScope`, `ScopedValue` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| Wi-Fi station | ✓ | ✓ | Add-on | ✓ | ✓ | ✓ | Linux side | ✓ | — |
| Wi-Fi access point | ✓ | ✓ | Add-on | ✓ | — | ✓ | — | ✓ | — |
| HTTP client | ✓ | ✓ | Add-on | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| HTTPS client | ✓ | ✓ | Add-on | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| HTTP server | ✓ | ✓ | Add-on | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| HTTPS server | ✓ | ✓ | Add-on | ✓ | — | ✓ | ✓ | — | — |
| Onboard microSD (`MCU.getSdCard()`) | — | — | ✓ | ✓ | ✓ | — | — | — | — |
| Email over TLS (`Smtp.sendTls`, `Pop3Client`) | ✓ | ✓ | Add-on | ✓ | — | ✓ | — | ✓ | — |
| Email over STARTTLS (`Smtp.send`) | ✓ | ✓ | Add-on | — | ✓ | — | — | ✓ | — |
| Bluetooth LE | ✓ | ✓ | Add-on, scan only | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| USB HID mouse | ✓ | ✓ | — | ✓ | — | ✓ | — | ✓ | — |
| Bluetooth LE input devices (`BluetoothHidHost`) | — | — | Add-on | — | — | — | ✓ | — | — |
| Bluetooth LE HID keyboard (`MCU.getBluetoothKeyboard()`) | — | ✓ | — | ✓ | ✓ | — | — | — | — |
| Onboard LED matrix | — | — | — | — | — | — | ✓ | ✓ | — |
| Camera (`MCU.getCamera()`) | — | — | — | — | ✓ | — | — | — | — |
| `@Watchdog` | ✓ | ✓ | ✓ | ✓ | — | ✓ | — | ✓ | ✓ |
| `UUID.randomUUID()` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `SecretStore` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ | ✓ |
| Display, keyboard, speaker, battery | — | — | ✓ (no keyboard) | ✓ | — | — | — | — | — |

Legend: ✓ supported · — not available

The AI Thinker ESP32-CAM supports Wi-Fi station and access-point modes, HTTPS server sessions, both implicit-TLS and
STARTTLS email, the onboard microSD socket, Bluetooth LE for LEGO Powered Up, the OV2640 camera, HTTP response
streaming, explicit external-memory buffers, the task watchdog, hardware-random UUIDs and double-precision `Math`. It has no
native USB HID controller, onboard LED matrix or onboard IMU.

**Add-on** means the feature needs the [Stamp-AddOn C6](../../boards/esp32/m5stack-core-p4x#wi-fi-with-the-stamp-addon-c6): the M5Stack
CoreP4X has no radio of its own.

The UNO R3 also supports `UUID.randomUUID()`, but its AVR implementation is non-cryptographic and suitable only for
best-effort identities, never for secrets, tokens or authentication values.

The UNO R4 WiFi serves HTTP but not HTTPS: its ESP32-S3 coprocessor's firmware offers TLS only to clients, and the
RA4M1 has no room for a software TLS server.

**Linux side** means the board's Linux processor joins the Wi-Fi network and Juno uses its connection: see the
[UNO Q page](../../boards/arduino/arduino-uno-q#network). The UNO Q has no secret store, USB HID or watchdog support.

The compiler checks this table for you: a program that uses an API its target board does not support fails with a
`CompileException` naming the board and the missing capability. Some cells are compiled support that has not yet been run
on every physical board; each board's page notes what is confirmed on hardware.

## Secret storage

Juno's [`SecretStore`](../../apis/secrets) API reads named Wi-Fi, API and email credentials from the
board's built-in store: the Portenta H7's NXP SE050C2, ESP32 boards' NVS partitions, the Pico 2 W's TrustZone store,
or the UNO R3's EEPROM. The UNO Q has no store Juno can use. Secrets stay outside the firmware image and the SD card, although the NVS and EEPROM stores
are not secure elements and can be exposed by flash or EEPROM readout.

| Setup | Boards | Notes |
|---|---|---|
| Built in | Portenta H7 | The board includes an NXP SE050C2; `MCU.getSecretStore()` selects it by board, so programs use the same `SecretStore` API. |
| Built in, in flash | The ESP32 boards and UNO R4 WiFi | No crypto chip: `MCU.getSecretStore()` uses the board's NVS partition, which keeps the value out of the program but not out of flash. |
| Built in, protected by TrustZone | Raspberry Pi Pico 2 W | The store is fenced off by Juno's secure firmware, but it is not locked or encrypted. |
| Built in, in EEPROM | UNO R3 | No crypto chip: `MCU.getSecretStore()` uses the microcontroller's EEPROM, plain text that any flashed program or a programmer can read. |

The chip must be provisioned with `juno:secret` before the application reads its secrets by name. The [secure-element
guide](../../apis/secrets) covers provisioning, wiring, missing-secret handling and the current hardware-validation
status.

## Physical expansions

| Expansion | Portenta H7 | Nano ESP32 | M5Stack CoreP4X | M5Stack Cardputer | AI Thinker ESP32-CAM | Raspberry Pi Pico 2 W | UNO Q | UNO R4 WiFi | UNO R3 |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| SD card | — | Carrier | Built-in | Built-in | Built-in | — | Shield | Shield | Shield |
| Grove sockets | — | Carrier | — | — | — | Shield | — | Shield | Shield |
| Portenta Hat Carrier | Carrier | — | — | — | — | — | — | — | — |
| 9 Axis Motion Shield | — | — | — | — | — | — | — | Shield | Shield |
| LCD Keypad Shield | — | — | — | — | — | — | — | Shield | Shield |
| Data Logger Shield | — | — | — | — | — | — | — | Shield | Shield |
| TFT Touch Shield | — | — | — | — | — | — | Shield | Shield | — |
| USB Host Shield | — | — | — | — | — | — | — | Shield | — |
| PCA9685 PWM and Servo Shield | — | — | — | — | — | — | — | Shield | — |

Legend: ✓ supported · — not available

The Grove infrared emitter and receiver provide an Infrared link to LEGO RCX systems through the supported Grove
expansion hardware.

## Reading the board services through `MCU`

Every board's own services come from one facade, `MCU`, and the board is chosen by `@Board` or the build's `juno.board`
option. A getter the target does not provide is rejected at compile time, and the diagnostic names the getter and the
board. A multi-board program must support each reachable getter on every declared board, even when the build selects one
of them. Get services once at startup and pass the interfaces to application objects so desktop tests can substitute
mocks.

| Method | Returns | Availability |
|---|---|---|
| `getGpio()` | `Gpio` | Every board |
| `getI2c()` | `I2c` | Every board |
| `getSpi()` | `Spi` | Every board |
| `getClock()` | `Clock` | Every board |
| `getBoardModel()` | `BoardModel` | Every board |
| `getBoardMemory()` | `BoardMemory` | Every board |
| `getWifi()` | `Wifi` | Every board except UNO R3 and M5Stack CoreP4X, which gets it from `StampAddOnC6` |
| `getBluetoothLe()` | `BluetoothLe` | Every board except UNO R3 and M5Stack CoreP4X, which only scans, through `StampAddOnC6` |
| `getBluetoothHidHost()` | `BluetoothHidHost` | UNO Q; M5Stack CoreP4X gets it from `StampAddOnC6` |
| `getMouse()` | `Mouse` | Portenta H7, Nano ESP32, M5Stack Cardputer, Raspberry Pi Pico 2 W and UNO R4 WiFi |
| `getBluetoothKeyboard()` | `BluetoothKeyboard` | Nano ESP32, M5Stack Cardputer, AI Thinker ESP32-CAM and LILYGO T-Display-S3 |
| `getCamera()` | `Camera` | AI Thinker ESP32-CAM |
| `getSdCard()` | `SdCard` | M5Stack Cardputer, M5Stack CoreP4X and AI Thinker ESP32-CAM; shields and carriers expose their own card getters |
| `getDisplay()` | `Display` | The M5Stack boards, LILYGO T-Display-S3, UNO R4 WiFi and UNO Q |
| `getTouchScreen()` | `MultiTouchScreen` | M5Stack CoreP4X |
| `getKeyboard()` | `Keyboard` | M5Stack Cardputer |
| `getAudio()` | `Audio` | The M5Stack boards |
| `getBattery()` | `Battery` | The M5Stack boards |
| `getSecretStore()` | `SecretStore` | Every board except UNO Q; the backing store differs by board |
| `getLanguageModel()` | `LanguageModel` | When a compatible JLM1 model is linked for the target board |
| `getDecisionModel()` | `DecisionModel` | When a compatible JDM1 model is linked for the target board |
