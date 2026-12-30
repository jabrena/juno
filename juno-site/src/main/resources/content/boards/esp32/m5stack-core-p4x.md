---
title: "M5Stack CoreP4X"
description: "Board notes for the M5Stack CoreP4X: ESP32-P4 (RISC-V), touch display, audio, IMU, microSD, and Wi-Fi through the Stamp-AddOn C6."
layout: page
---

The M5Stack CoreP4X is a controller built around the ESP32-P4, whose two main cores are RISC-V. Juno has a backend of
its own for it, in assembly and through LLVM. The board has a 480 × 480 touch display, a speaker, two microphones, an
IMU, a real-time clock and a microSD socket, all reached through the usual `MCU` facade.

The ESP32-P4 has no radio. Wi-Fi comes from M5Stack's
[Stamp-AddOn C6 For P4](https://docs.m5stack.com/en/stamp/Stamp-AddOn_C6_For_P4), which is sold separately: see
[Wi-Fi with the Stamp-AddOn C6](#wi-fi-with-the-stamp-addon-c6).

<img src="../../../images/boards/m5stack-core-p4x.png" alt="M5Stack CoreP4X" width="280">

## Core specification

| Characteristic | M5Stack CoreP4X |
|---|---:|
| Microcontroller | Espressif ESP32-P4 |
| CPU architecture | Dual-core 32-bit RISC-V |
| CPU clock | 400 MHz (the M5Stack Arduino core sets 360 MHz) |
| Program flash | 16 MB |
| PSRAM | 32 MB |
| Display | 2.64" 480 × 480 color LCD, touch with up to five fingers |
| Built-in hardware | Speaker, two microphones, LSM6DS3TR-C IMU, RX8130 real-time clock, microSD socket |
| Built-in LED | None on a GPIO |
| Expansion | PORT.A (I²C, G16 and G18) and the M5-Bus |
| Arduino CLI FQBN | `m5stack:esp32:m5stack_corep4x` |
| Juno board id | `m5stack-core-p4x` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput` | ✓ | GPIO numbers are the ESP32-P4's own. `getBuiltinLed()` is rejected: the board has no LED on a GPIO. | |
| `Delay`, `Serial` | ✓ | `Serial` over the USB-C debug port, at 115200 baud. | [`SerialCounter`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/serial/SerialCounter.java) |
| Classes, interfaces, lambdas and exceptions | ✓ | | [`Inheritance`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Inheritance.java), [`Lambdas`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Lambdas.java) |
| `BigInteger`, `BigDecimal`, double-precision math, UUIDs | ✓ | `float` uses the FPU; `double` runs in software. | [`BigNumberValues`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/BigNumberValues.java), [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Virtual threads and structured concurrency | ✓ | On both cores. | [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java), [`StructuredConcurrency`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/StructuredConcurrency.java) |
| Display and touch | ✓ | `MCU.getDisplay()`, and `MCU.getTouchScreen()` for up to five fingers. | [`CoreP4xTouchPaint`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xTouchPaint.java) |
| Speaker | ✓ | `MCU.getAudio()`: `tone`, `play`, `setVolume`, `stop`. | [`CoreP4xSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xSpeaker.java) |
| Microphones | ✓ | `MCU.getMicrophones()` returns two, which record at the same time. | [`CoreP4xVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xVoiceRecorder.java) |
| IMU | ✓ | `MCU.getAccelerometer()` and `MCU.getGyroscope()`. | [`CoreP4xImu`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xImu.java) |
| Real-time clock | ✓ | `MCU.getRtc()` keeps the time while the board is off. | [`CoreP4xRtc`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xRtc.java) |
| microSD | ✓ | `MCU.getSdCard()`. | [`CoreP4xSdCard`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xSdCard.java) |
| Battery | ✓ | `MCU.getBattery()`: level, voltage and charging state. Not yet tried with a battery fitted. | [`CoreP4xBattery`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xBattery.java) |
| PSRAM (`ExternalMemory`) | ✓ | Byte buffers and primitive arrays in the 32 MB of PSRAM. | [`CoreP4xVoiceRecorder`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xVoiceRecorder.java) |
| Secret store | ✓ | `wifi.ssid`, `wifi.password` and other secrets, provisioned with `juno:secret`. | [`SecretStoreCheck`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretStoreCheck.java) |
| `@Watchdog` | ✓ | The timeout is rounded up to whole seconds. | |
| Over-the-air updates | ✓ | `MCU.getOta()`; needs the add-on to download the image. Rollback has not been tried on the board. | |
| Wi-Fi, sockets, SNTP | Add-on | Station, access point, scan, TCP and UDP. | [`CoreP4xWifiScan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xWifiScan.java), [`CoreP4xWifiStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xWifiStatus.java), [`CoreP4xWifiProvisioning`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xWifiProvisioning.java), [`CoreP4xHttpFlashResource`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xHttpFlashResource.java) |
| `java.net.http`, `HttpServer` and `HttpsServer` | Add-on | TLS 1.2, as on the other ESP32 boards. | [`CoreP4xHttpsGet`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xHttpsGet.java) |
| Bluetooth LE | Add-on, scan only | Lists the devices nearby. Connecting and advertising are not available. | [`CoreP4xBleScan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xBleScan.java) |
| Bluetooth LE joysticks and other input devices | Add-on | `BluetoothHidHost` pairs with the device and reads its reports. Tried with the VR-PARK joystick. | [`CoreP4xVrParkJoystick`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xVrParkJoystick.java) |
| Ethernet, USB host, camera connector, infrared | — | The board has the hardware; Juno does not reach it yet. | |

## Wi-Fi with the Stamp-AddOn C6

A program takes its `Wifi` from the add-on instead of from `MCU.getWifi()`, which the compiler rejects on this board.
Sockets, SNTP, HTTP and HTTPS then work as on a board with a radio of its own. A program that uses them without the
add-on does not compile, and the error names `StampAddOnC6`.

```java
StampAddOnC6 addOn = new StampAddOnC6();
if (!addOn.begin()) {
    Serial.println("no Stamp-AddOn C6");
}
Wifi wifi = addOn.getWifi();
wifi.begin(secrets.getString("wifi.ssid"), secrets.getString("wifi.password"));
```

- `begin()` takes two to three seconds. When the add-on is missing or does not answer it returns `false`, the board
  keeps running, and the next call tries again. Until it answers, `wifi.status()` is `Wifi.STATUS_NO_SHIELD`.
- The C6 has a 2.4 GHz radio only: a 5 GHz network is reported as not found.
- Juno was tested with the ESP-Hosted firmware 2.12.1 on the C6.

## Bluetooth LE with the Stamp-AddOn C6

`addOn.getBluetoothLe()` lists the Bluetooth LE devices nearby, with their name, address, signal strength and
manufacturer data, also while the add-on's Wi-Fi is in use:

```java
BluetoothLe radio = addOn.getBluetoothLe();
int devices = radio.scan(4000);
```

- `scan` returns `-1` when the add-on is missing or does not answer.
- The compiler rejects `MCU.getBluetoothLe()`, `BluetoothLe` connections and advertising on this board.
- The C6 has no classic Bluetooth, so devices that only speak that, such as many older gamepads and speakers, do not
  appear.

## A Bluetooth LE joystick

`addOn.getBluetoothHidHost()` pairs with a Bluetooth LE input device by the name it advertises, as a phone would, and
reads the reports it sends. `VrParkJoystick` turns the reports of the VR-PARK joystick into a direction and a button:

```java
VrParkJoystick joystick = new VrParkJoystick(addOn.getBluetoothHidHost());
if (joystick.connect(15_000)) {
    while (joystick.isConnected()) {
        while (joystick.poll()) {
            Serial.println(joystick.x());
            Serial.println(joystick.pressed());
        }
        Delay.millis(10);
    }
}
```

- Disconnect the joystick from the phone first: it only advertises while nothing is connected to it.
- `pressed()` is `A`, `B`, `C`, `D` or `NONE`. The joystick sends a press as a short pulse, so a program sees that a
  button was pressed, not how long it is held.
- `x()` and `y()` are for the joystick held sideways, with the stick on the right. For upright, with the stick on top,
  call `setOrientation(VrParkJoystick.Orientation.VERTICAL)`.
- The two buttons on the front edge send the same as `A` (left) and `B` (right), so a program cannot tell them apart.
- The `@` button sends nothing: it changes the joystick's own mode. When the stick does not answer, hold `@` and press
  `D` for the mouse mode, the one `VrParkJoystick` reads.
- For another input device, read the reports from `BluetoothHidHost` itself: `read` returns the oldest one, with its
  report identifier first. Up to 32 reports wait for the program; later ones are lost.

## ASM and LLVM speed

Measured on the board with Juno's own benchmarks, each built with the assembly backend and with LLVM. A smaller time is
better; each is the best of several runs.

| Benchmark | ASM | LLVM | LLVM is |
|---|---:|---:|---:|
| 12 queens, `int` recursion | 439.0 ms | 141.5 ms | 3.1× faster |
| Sieve of Eratosthenes to 10,000 | 8.08 ms | 3.14 ms | 2.6× faster |
| Interface call | 388 ns | 125 ns | 3.1× faster |
| Virtual call | 249 ns | 87 ns | 2.9× faster |
| Lambda call | 393 ns | 136 ns | 2.9× faster |
| `instanceof` | 323 ns | 127 ns | 2.5× faster |
| Two-dimensional array access | 432 ns | 130 ns | 3.3× faster |
| Throw and catch | 1,022 ns | 607 ns | 1.7× faster |
| 10,000,000 passes of a `volatile` loop | 1,259 ms | 630 ms | 2.0× faster |
| Pin toggle, high and low | 1.15 µs | 1.11 µs | about the same |

The nanosecond rows are the time per pass of the benchmark's loop, which does a little more than the operation it is
named after.

The program's size barely changes with the backend, because most of it is the Arduino core:

| Program | Flash, ASM | Flash, LLVM | Static RAM, both |
|---|---:|---:|---:|
| `IntBenchmark` | 324,210 bytes | 323,792 bytes | 89,932 bytes |
| `ObjectModelBenchmark` | 334,850 bytes | 332,358 bytes | 90,048 bytes |
| `NQueensBenchmark` | 338,464 bytes | 336,666 bytes | 97,716 bytes |

The static RAM includes the default 64 KB arena.

Using both cores helps this kind of work little for now. `NQueensBenchmark` solves 12 queens on one thread, then splits
the same work over two:

| 12 queens | One thread | Two threads | Speed-up |
|---|---:|---:|---:|
| ASM | 460.0 ms | 336.9 ms | 1.36× |
| LLVM | 163.5 ms | 184.0 ms | 0.88×, slower than one thread |

For a short calculation built with LLVM, one thread is the better choice on this board.

The benchmarks are
[`IntBenchmark`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/IntBenchmark.java),
[`ObjectModelBenchmark`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/ObjectModelBenchmark.java),
[`NQueensBenchmark`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/concurrency/NQueensBenchmark.java)
and
[`CoreP4xLoopAndGpioBenchmark`](https://github.com/jabrena/juno/blob/main/juno-benchmark/Juno/src/main/java/io/github/jabrena/juno/benchmark/CoreP4xLoopAndGpioBenchmark.java).

## Building and flashing

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.m5stack.CoreP4xTouchPaint \
  -Djuno.board=m5stack-core-p4x -Djuno.port=<serial port>
```

Add `-Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>` for the LLVM backend. It needs the same
[esp-clang](../../../features/juno-maven-plugin#installing-esp-clang) as the other ESP32 boards.

## Product documentation

The board details and pin map are maintained in [M5Stack's CoreP4X documentation](https://docs.m5stack.com/en/core/CoreP4X).
