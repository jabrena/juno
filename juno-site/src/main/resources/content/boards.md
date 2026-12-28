---
title: "Boards"
description: "The boards Juno compiles for, side by side: hardware, memory and backend details."
layout: page
---

Juno compiles the same Java program for eleven boards through four backends: **AVR** for the 8-bit
UNO R3, **Thumb-2** for the Arm Cortex-M UNO R4 WiFi, UNO Q, Raspberry Pi Pico 2 W and Portenta H7,
**Xtensa** for the M5Stack Chain Captain, LILYGO T-Display-S3, Nano ESP32, M5Stack Cardputer and AI Thinker ESP32-CAM, and
**RISC-V** for the M5Stack CoreP4X. Pick the target with the entry point's
`@Board` annotation or with `-Djuno.board=<id>`.

<img src="../images/boards/juno-020-boards-supported.png" alt="Juno supported boards" width="720">

## Boards supported

| Category | Board |
| --- | --- |
| [ESP32](esp32) | [M5Stack CoreP4X](esp32/m5stack-core-p4x) |
| [ESP32](esp32) | [M5Stack Chain Captain](esp32/m5stack-chain-captain) |
| [ESP32](esp32) | [LILYGO T-Display-S3](esp32/lilygo-t-display-s3) |
| [ESP32](esp32) | [M5Stack Cardputer](esp32/m5stack-cardputer) |
| [ESP32](esp32) | [AI Thinker ESP32-CAM](esp32/ai-thinker-esp32-cam) |
| [Arduino](arduino) | [Arduino Portenta H7](arduino/arduino-portenta-h7) |
| [Arduino](arduino) | [Arduino Nano ESP32](arduino/arduino-nano-esp32) |
| [Arduino](arduino) | [Arduino UNO Q](arduino/arduino-uno-q) |
| [Arduino](arduino) | [Arduino UNO R4 WiFi](arduino/arduino-uno-r4-wifi) |
| [Arduino](arduino) | [Arduino UNO R3](arduino/arduino-uno-r3) |
| [Others](others) | [Raspberry Pi Pico 2 W](others/raspberry-pi-pico-2-w) |
