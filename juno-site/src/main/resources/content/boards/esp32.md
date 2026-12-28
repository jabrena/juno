---
title: "ESP32 boards"
description: "The ESP32 boards Juno compiles for, with their hardware side by side."
layout: page
---

Juno compiles for six Espressif ESP32 boards. Five use its **Xtensa** backend: four ESP32-S3 boards with a dual-core LX7 and the original ESP32 on the AI Thinker ESP32-CAM. The M5Stack CoreP4X has an ESP32-P4 and uses the **RISC-V** backend.

## Hardware at a glance

|  | [M5Stack CoreP4X](m5stack-core-p4x) | [M5Stack Chain Captain](m5stack-chain-captain) | [LILYGO T-Display-S3](lilygo-t-display-s3) | [Arduino Nano ESP32](../arduino/arduino-nano-esp32) | [M5Stack Cardputer](m5stack-cardputer) | [AI Thinker ESP32-CAM](ai-thinker-esp32-cam) |
| --- | --- | --- | --- | --- | --- | --- |
| Microcontroller | ESP32-P4 | ESP32-S3 | ESP32-S3 | ESP32-S3 | ESP32-S3 | ESP32 |
| SoC | ESP32-P4NRW32X (Stamp-P4X module) | ESP32-S3R8 | ESP32-S3R8 | ESP32-S3R8 (u-blox NORA-W106 module) | ESP32-S3FN8 (M5StampS3 module) | ESP32-D0WDQ6 (AI Thinker ESP32-S module) |
| CPU | Dual-core 32-bit RISC-V | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX7 | Dual-core 32-bit Xtensa LX6 |
| Clock | 400 MHz | 240 MHz | 240 MHz | 240 MHz | 240 MHz | 240 MHz |
| Flash | 16 MB | 16 MB | 16 MB | 16 MB | 8 MB | 4 MB |
| SRAM | 768 kB | 512 kB | 512 kB | 512 kB | 512 kB | 520 kB |
| PSRAM | 32 MB | 8 MB | 8 MB | 8 MB | — | 4 MB |
| Logic level | 3.3 V | 3.3 V | 3.3 V | 3.3 V | 3.3 V | 3.3 V |
| Wi-Fi | With the Stamp-AddOn C6 | Wi-Fi | Wi-Fi | Wi-Fi | Wi-Fi | Wi-Fi |
| Bluetooth | — | BLE | BLE | BLE | BLE | BLE |
| Display | 480 × 480 color touch display | 240 × 240 color display | 320 × 170 color display | — | 240 × 135 color display | — |
| Keyboard | — | — | — | — | Built-in keyboard | — |
| Buttons | — | PREV, OK and NEXT buttons | BOOT and KEY buttons | — | — | — |
| Speaker | Built-in speaker | Built-in speaker | — | — | Built-in speaker | — |
| Microphone | Two built-in microphones | Built-in microphone | — | — | — | — |
| MicroSD reader | Built-in microSD reader | — | — | — | Built-in microSD reader | — |
| Camera | — | — | — | — | — | OV2640 camera |
