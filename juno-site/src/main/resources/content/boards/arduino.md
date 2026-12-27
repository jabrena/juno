---
title: "Arduino boards"
description: "The Arduino boards Juno compiles for, with their hardware side by side."
layout: page
---

Juno compiles for five Arduino boards: the Portenta H7, the UNO Q and the UNO R4 WiFi through its **Thumb-2** backend for Arm Cortex-M, the Nano ESP32 through its **Xtensa** backend, and the 8-bit UNO R3 through its **AVR** backend. The Nano ESP32 is also listed with the [ESP32 boards](../esp32).

## Hardware at a glance

|  | [Arduino Portenta H7](arduino-portenta-h7) | [Arduino Nano ESP32](arduino-nano-esp32) | [Arduino UNO Q](arduino-uno-q) | [Arduino UNO R4 WiFi](arduino-uno-r4-wifi) | [Arduino UNO R3](arduino-uno-r3) |
| --- | --- | --- | --- | --- | --- |
| Microcontroller | STM32H7 | ESP32-S3 | STM32U5 | Renesas RA4M1 | ATmega328P |
| SoC | STM32H747XIH6 | ESP32-S3R8 (u-blox NORA-W106 module) | STM32U585AIGT6, next to a Qualcomm QRB2210 running Linux | R7FA4M1AB3CFM | ATmega328P-PU |
| CPU | Cortex-M7 at 480 MHz; M4 at 240 MHz | Dual-core 32-bit Xtensa LX7 | 32-bit Cortex-M33 with FPU | 32-bit Cortex-M4F | 8-bit AVR |
| Clock | 480 MHz (M7) | 240 MHz | 160 MHz | 48 MHz | 16 MHz |
| Flash | 2 MB internal + 16 MB NOR | 16 MB | 2 MB | 256 kB | 32 kB |
| SRAM | 1 MB | 512 kB | 786 kB | 32 kB | 2 kB |
| SDRAM | 8 MB | — | — | — | — |
| PSRAM | — | 8 MB | — | — | — |
| Logic level | 3.3 V | 3.3 V | 3.3 V | 5 V | 5 V |
| Wi-Fi | Wi-Fi | Wi-Fi | On the Linux side; not used by Juno yet | ESP32-S3 Wi-Fi | None |
| Bluetooth | BLE | BLE | On the Linux side; not used by Juno yet | ESP32-S3 BLE | None |
| Display | — | — | 13×8 LED matrix display | 12×8 LED matrix display | — |
| Keyboard | — | — | — | — | — |
| Buttons | — | — | — | — | — |
| Speaker | — | — | — | — | — |
| Microphone | — | — | — | — | — |
| MicroSD reader | — | — | — | — | — |
| Camera | — | — | — | — | — |
