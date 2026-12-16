---
title: "M5Stack Chain Captain"
description: "Board notes for the M5Stack Chain Captain: ESP32-S3, display, buttons, audio, battery and Wi-Fi."
layout: page
---

The M5Stack Chain Captain is an ESP32-S3R8 controller in the M5Stack Chain family. Juno supports its GPIO, USB serial,
Wi-Fi, 240 × 240 display, four buttons (A/B/C and PMIC-managed power), speaker, microphone, battery and M5Unified
internal I²C bus through the usual `MCU` facade.

<img src="../../images/boards/m5stack-chain-captain.png" alt="M5Stack Chain Captain" width="280">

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

## Build and flash

Install the M5Stack ESP32 core and the M5Unified/M5GFX libraries, then generate a sketch:

```bash
./mvnw -f juno-examples/pom.xml compile juno:compile \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=m5stack-chain-captain
```

The board uses native USB serial. Pass `-Djuno.port=<PORT>` when flashing a specific connected device, and follow a
flash with `juno:monitor` to inspect serial output.

The board details and pin map are maintained in [M5Stack's Chain Captain documentation](https://docs.m5stack.com/en/chain/Chain_Captain).
