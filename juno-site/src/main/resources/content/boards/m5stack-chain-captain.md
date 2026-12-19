---
title: "M5Stack Chain Captain"
description: "Board notes for the M5Stack Chain Captain: ESP32-S3, display, buttons, audio, battery and Wi-Fi."
layout: page
---

The M5Stack Chain Captain is an ESP32-S3R8 controller in the M5Stack Chain family. Juno supports its GPIO, USB serial,
Wi-Fi, Bluetooth LE, 240 × 240 display, four buttons (A/B/C and PMIC-managed power), speaker, microphone, battery and
M5Unified internal I²C bus through the usual `MCU` facade.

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

## Bluetooth LE scan

`MCU.getBluetoothLe().scan(durationMillis)` listens to every advertising device for a while, without connecting, and
keeps up to `BluetoothLe.SCAN_CAPACITY` (24) of them, strongest signal first. `scannedAddress`, `scannedName` and
`scannedRssi` then read each one into caller-owned arrays, so a scan loop allocates nothing.
[`ChainCaptainBleScan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainBleScan.java)
scans every four seconds and lists the devices on the display, one per line with their name (or the end of their
address) and RSSI colored by strength, and on USB serial with full addresses:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.m5stack.ChainCaptainBleScan \
  -Djuno.board=m5stack-chain-captain -Djuno.port=<PORT>
```

The scan works on every board with `getBluetoothLe()`; the Raspberry Pi Pico 2 W reports no RSSI (0), since its BLE
library keeps it private.

The board details and pin map are maintained in [M5Stack's Chain Captain documentation](https://docs.m5stack.com/en/chain/Chain_Captain).
