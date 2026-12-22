---
title: "Boards"
description: "The boards Juno compiles for, side by side: hardware, memory and backend details."
layout: page
---

Juno compiles the same Java program for nine boards through four backends: **AVR** for the 8-bit
UNO R3, **Thumb-2** for the Arm Cortex-M UNO R4 WiFi, Raspberry Pi Pico 2 W and Portenta H7,
and **Xtensa** for the M5Stack Chain Captain, LILYGO T-Display-S3, Nano ESP32, M5Stack Cardputer and AI Thinker ESP32-CAM. Pick the target with the entry point's
`@Board` annotation or with `-Djuno.board=<id>`.

<img src="../images/boards/juno-020-boards-supported.png" alt="Juno supported boards" width="720">

## Hardware at a glance

Boards are ordered by clock speed, then flash, SRAM and PSRAM, highest first. PSRAM is external RAM on the
module, slower than the SRAM inside the chip.

Juno never places ordinary Java objects, arrays or stacks in PSRAM. The Nano ESP32, LILYGO T-Display-S3 and AI Thinker ESP32-CAM expose the
static `ExternalMemory` byte-buffer API; the camera board also keeps its driver-owned frame buffers there behind `Camera`.

### ESP32 boards

|  | M5Stack Chain Captain | LILYGO T-Display-S3 | Nano ESP32 | M5Stack Cardputer | AI Thinker ESP32-CAM |
| --- | --- | --- | --- | --- | --- |
| Microcontroller | ESP32-S3 | ESP32-S3 | ESP32-S3 | ESP32-S3 | ESP32 |
| SoC | ESP32-S3R8 | ESP32-S3R8 | ESP32-S3R8 (u-blox NORA-W106 module) | ESP32-S3FN8 (M5StampS3 module) | ESP32-D0WDQ6 (AI Thinker ESP32-S module) |
| CPU | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX6 |
| Clock | 240 MHz | 240 MHz | 240 MHz | 240 MHz | 240 MHz |
| Flash | 16 MB | 16 MB | 16 MB | 8 MB | 4 MB |
| SRAM | 512 kB | 512 kB | 512 kB | 512 kB | 520 kB |
| PSRAM | 8 MB | 8 MB | 8 MB | — | 4 MB |
| Logic level | 3.3 V | 3.3 V | 3.3 V | 3.3 V | 3.3 V |
| Wi-Fi | Wi-Fi | Wi-Fi | Wi-Fi | Wi-Fi | Wi-Fi |
| Bluetooth | BLE | BLE | BLE | BLE | BLE |
| Display | 240 × 240 color display | 320 × 170 color display | — | 240 × 135 color display | — |
| Keyboard | — | — | — | Built-in keyboard | — |
| Buttons | PREV, OK and NEXT buttons | BOOT and KEY buttons | — | — | — |
| Speaker | Built-in speaker | — | — | Built-in speaker | — |
| Microphone | Built-in microphone | — | — | — | — |
| MicroSD reader | — | — | — | Built-in microSD reader | — |
| Camera | — | — | — | — | OV2640 camera |

### Arduino boards

|  | Portenta H7 | UNO R4 WiFi | UNO R3 |
| --- | --- | --- | --- |
| Microcontroller | STM32H7 | Renesas RA4M1 | ATmega328P |
| SoC | STM32H747XIH6 | R7FA4M1AB3CFM | ATmega328P-PU |
| CPU | Cortex-M7 at 480 MHz; M4 at 240 MHz | 32-bit Cortex-M4F | 8-bit AVR |
| Clock | 480 MHz (M7) | 48 MHz | 16 MHz |
| Flash | 2 MB internal + 16 MB NOR | 256 kB | 32 kB |
| SRAM | 1 MB | 32 kB | 2 kB |
| SDRAM | 8 MB | — | — |
| PSRAM | — | — | — |
| Logic level | 3.3 V | 5 V | 5 V |
| Wi-Fi | Wi-Fi | ESP32-S3 Wi-Fi | None |
| Bluetooth | BLE | ESP32-S3 BLE | None |
| Display | — | 12×8 LED matrix display | — |
| Keyboard | — | — | — |
| Buttons | — | — | — |
| Speaker | — | — | — |
| Microphone | — | — | — |
| MicroSD reader | — | — | — |
| Camera | — | — | — |

### Other boards

|  | Raspberry Pi Pico 2 W |
| --- | --- |
| Microcontroller | RP2350 |
| SoC | RP2350A |
| CPU | Dual-core 32-bit Cortex-M33F |
| Clock | 150 MHz |
| Flash | 4 MB |
| SRAM | 520 kB |
| SDRAM | — |
| PSRAM | — |
| Logic level | 3.3 V |
| Wi-Fi | CYW43439 Wi-Fi |
| Bluetooth | CYW43439 BLE |
| Display | — |
| Keyboard | — |
| Buttons | — |
| Speaker | — |
| Microphone | — |
| MicroSD reader | — |
| Camera | — |
