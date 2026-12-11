---
title: "Arduino Portenta H7"
description: "Board notes for the Arduino Portenta H7 M7 core and what Juno supports on it so far."
layout: page
---

The Arduino Portenta H7 is a dual-core STM32H747 board. Juno targets its Cortex-M7 core through Arduino's Mbed
Portenta core, and the Cortex-M4 runs Java threads too, as a second carrier. The
M7 runs at up to 480 MHz and has a
double-precision floating-point unit, while the board provides 2 MB of internal flash, 1 MB of internal RAM, external
flash and SDRAM, Wi-Fi, Bluetooth, Ethernet and a built-in RGB LED.

<img src="../../images/boards/arduino-portenta-h7.png" alt="Arduino Portenta H7" width="280">

## Core specification

| Characteristic | Portenta H7 |
|---|---:|
| Main microcontroller | STMicroelectronics STM32H747XI |
| Juno target core | 32-bit Arm Cortex-M7 at 480 MHz |
| Companion core | Arm Cortex-M4 at 240 MHz: a second carrier for Java threads |
| Program flash | 2 MB internal, plus 16 MB NOR flash |
| SRAM | 1 MB internal, plus 8 MB SDRAM |
| Logic and operating voltage | 3.3 V |
| USB connector | USB-C |
| Built-in RGB LED | Arduino pin 24 (`LED_BUILTIN`) |
| Wireless connectivity | 2.4 GHz Wi-Fi and Bluetooth Low Energy |
| Ethernet | 10/100 Mbps through the onboard Ethernet interface |
| Secure element | NXP SE050C2, read through `SecretStore` |
| Arduino CLI FQBN | `arduino:mbed_portenta:envie_m7` |
| Juno board id | `arduino-portenta-h7` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput`, analog input | ✓ | `D0`–`D13` and `A0`–`A5` use the Portenta M7 pin context; `A0`–`A5` map to Arduino pins 15–20. | [`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) |
| Built-in RGB LED | ✓ | The Portenta variant exposes `LED_BUILTIN` as Arduino pin 24. | [`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) |
| `Delay`, `Clock`, `Serial` | ✓ | Serial output uses the native USB connection. | |
| Explicit external-memory buffers | ✓ | `ExternalMemory` allocates caller-owned byte buffers in the board's 8 MB SDRAM. | [`ExternalMemoryPayload`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/memory/ExternalMemoryPayload.java) |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ | Runs in Juno's fixed arena. | [`BigNumberValues`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/BigNumberValues.java) |
| Objects, arrays, inheritance, static and interface calls | ✓ | | |
| Wi-Fi station and access-point modes | ✓ | Uses the Mbed core's `WiFi.h` transport, including the Portenta-specific `beginAP(ssid, password)` overload. | [`WifiStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/WifiStatus.java) |
| HTTP and HTTPS client/server | ✓ | Plain HTTP uses the Mbed Wi-Fi sockets; HTTPS clients use `WiFiSSLClient`, and the HTTPS server uses the core's bundled mbedTLS. Confirmed on hardware: the HTTP and HTTPS clients, a plain HTTP server on port 80 through the JDK `com.sun.net.httpserver` API, with Wi-Fi credentials from the SE050C2 secret store and the Hat Carrier's MHS-3.5 TFT as its LED ([`PortentaHttpServer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/PortentaHttpServer.java)). The [`Mailbox`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/mailbox/server/Mailbox.java) serves HTTPS through the JDK `HttpsServer`, with its certificate and key on the Hat Carrier's microSD card. | [`HttpsMethods`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/HttpsMethods.java) |
| Email over TLS and STARTTLS | ✓ | `Smtp.send` upgrades a TCP socket to TLS with Mbed's `TLSSocketWrapper` and checks the server certificate against the bundled Mozilla roots; `Smtp.sendTls` and `Pop3Client` use the Portenta's TLS client. Credentials come from `SecretStore`. Confirmed on hardware: STARTTLS on port 587, implicit TLS on port 465 and POP3 on port 995. | [`PortentaEmailSmoke`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/PortentaEmailSmoke.java) |
| Bluetooth LE | ✓ | Uses the ArduinoBLE library for the Powered Up central runtime. | [`PoweredUpHubHello`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/lego/poweredup/PoweredUpHubHello.java) |
| Double-precision `java.lang.Math` | ✓ | The M7's floating-point toolchain assembles Juno's double runtime. | [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Threads, locks, structured concurrency and scoped values | ✓ | Uses the Portenta Mbed RTOS carrier for Java threads, locks, structured task scopes and scoped-value bindings. Confirmed on hardware with soak programs that repeated their concurrent work every round. | [`ThreadStartAndJoin`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/concurrency/ThreadStartAndJoin.java), [`Locks`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/concurrency/Locks.java), [`StructuredRace`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/concurrency/StructuredRace.java), [`Synchronization`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Synchronization.java) |
| USB HID mouse | ✓ | Uses the Mbed core's `USBMouse`. | [`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) |
| USB host | ✓ | The Hat Carrier's USB-A socket is the H7's full-speed USB port in host mode, through Arduino's `Arduino_USBHostMbed5` library (`arduino-cli lib install Arduino_USBHostMbed5`); the USB-C port keeps the serial monitor. `PortentaHatCarrier.getUsbHost()` takes the same `Cp210xSerial` and RPLIDAR drivers as the UNO R4's USB Host Shield. Confirmed on hardware with an RPLIDAR A2M8 and an RPLIDAR S2M1. | [`PortentaHatCarrierRplidarA2Scan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA2Scan.java), [`PortentaHatCarrierRplidarS2Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarS2Radar.java) |
| Watchdog | ✓ | Uses `mbed::Watchdog` behind `@Watchdog`. | [`GcDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/GcDemo.java) |
| Cryptographic UUID | ✓ | Uses the Mbed hardware entropy provider behind `UUID.randomUUID()`. | [`UuidValues`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/UuidValues.java) |
| `SecretStore` / SE050C2 | ✓ | The board's onboard NXP SE050C2 holds each name as a binary object; `MCU.getSecretStore()` picks that provider for this board, and the values are not embedded in firmware. Confirmed on hardware: writes, updates, per-name clears and the 63-byte maximum with [`SecretStoreCheck`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretStoreCheck.java), a reboot that joins Wi-Fi from the stored credentials, and `clearAll()`, a whole-chip wipe that erases the Wi-Fi and SMTP credentials too, checked with [`SecretClearAllRead`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretClearAllRead.java). | [`SecretWifiStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/SecretWifiStatus.java) |
| Ethernet | — | The hardware has Ethernet, but Juno has no Ethernet API/capability yet. | |

The Juno runtime emits a small C-linkage wrapper for the Mbed core's `pinMode` overload. This keeps generated
Thumb-2 assembly independent of C++ overload mangling while leaving the regular Arduino `digitalWrite`, `analogRead`
and `delay` calls on the core's native symbols. Optional networking, BLE, HID, watchdog, UUID and double-math helpers
are selected by reachability, so a GPIO-only sketch does not pull them into the image.

## Wi-Fi with SecretStore

Provision the SE050C2 with `wifi.ssid` and `wifi.password` (see [Secrets in a Secure
Element](../../api/storage/secure-element)), then compile the example for Portenta:

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.security.SecretWifiStatus \
  -Djuno.board=arduino-portenta-h7
```

The example reads both values from the secure element and prints only status, never the SSID or password. Flash it over
USB with `-Djuno.port=<serial-port>` and follow with `juno:monitor -Djuno.baudRate=115200`.

## Features

These examples need only a Portenta H7 and its USB-C cable.

### Blink the built-in RGB LED

`Blink` uses `MCU.getGpio().getBuiltinLed()`, so the same Java program can run on the Portenta H7 and the other
supported Juno boards:

```java
DigitalOutput led = DigitalOutput.of(MCU.getGpio().getBuiltinLed());

while (true) {
    led.high();
    Delay.millis(500);
    led.low();
    Delay.millis(500);
}
```

Build the generated sketch with the Portenta M7 target:

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-portenta-h7
```

Install the Mbed Portenta core once if needed:

```bash
arduino-cli core install arduino:mbed_portenta
```

Flash over USB serial by passing the Portenta's `/dev/cu.*` device to `juno:flash`:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-portenta-h7 \
  -Djuno.port=/dev/cu.usbmodem11201
```

The Portenta uploads with `dfu-util`, which stops with "More than one DFU capable USB device found" when another DFU
board is connected, a Nano ESP32 among them, since it offers DFU whenever it is plugged in. Name the Portenta by its USB
serial number to upload with both connected:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-portenta-h7 \
  -Djuno.port=/dev/cu.usbmodem11201 \
  -Djuno.dfuSerial=<Portenta USB serial>
```

The Portenta H7 Blink path has been uploaded successfully to the M7 core. `Blink` does not print serial output; use
`juno:monitor` after upload when testing an example that calls `Serial.begin(...)`.

## Shields

### Portenta Hat Carrier

<img src="../../images/shields/portenta-hat-carrier.png" alt="Arduino Portenta Hat Carrier" width="280">

The Arduino Portenta Hat Carrier (ASX00049) takes a Portenta H7 and adds a 40-pin Raspberry Pi header for HATs and a
microSD slot of its own. `PortentaHatCarrier` names the header pins and the slot, so a HAT's driver needs no hard-coded
numbers:

| Carrier part | Juno name | `PortentaHatCarrier` |
|---|---|---|
| Header pins 19, 21 and 23: SPI MOSI, MISO and SCLK | D8, D10 and D9 | The SPI bus, `MCU.getSpi()` |
| Header pin 24: SPI CE0 | D7 | `getLcdChipSelect()` |
| Header pin 18: data/command line | PI7 (raw index 161) | `getLcdDataCommand()` |
| Header pin 22: reset | D5 | `getLcdReset()` |
| Header pin 26: touch chip select | D4 | `getTouchChipSelect()` |
| microSD slot (J7) | SDMMC2 bus, no pin | `getSdCard()` |
| USB-A socket | The H7's full-speed USB port | `getUsbHost()` |

The microSD slot is on the H7's SDMMC2 bus, not on SPI, so it does not share the header's SPI bus with a HAT display.
The [ASX00049 datasheet](https://docs.arduino.cc/resources/datasheets/ASX00049-datasheet.pdf) has the full pinout.

The [Grove Base Hat for Raspberry Pi](../../third-parties/grove-system/grove-base-hat) plugs onto the same header and
gives the H7 Grove sockets: `GroveBaseHat` names D5, D16, D22, D24, D26 and PWM. The
[`PortentaGroveHatDht11`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/sensors/PortentaGroveHatDht11.java)
example reads a Grove DHT11 on its D5 socket.

#### Features

##### Read an RPLIDAR through the USB-A socket

The carrier's USB-A socket is the H7's full-speed USB port in host mode, so a USB device plugs straight in while the
USB-C port stays the serial monitor. `getUsbHost()` returns it as a `UsbHost`, the same interface the UNO R4's
[USB Host Shield](../../third-parties/arduino-shields/arduino-usb-host-shield) implements, so the `Cp210xSerial`, `RplidarA2`
and `RplidarA1` drivers run unchanged, and `RplidarS2` adds the RPLIDAR S2. Install the host library once:

```bash
arduino-cli lib install Arduino_USBHostMbed5
```

```java
UsbHost usb = new PortentaHatCarrier().getUsbHost();
RplidarA2 lidar = new RplidarA2(new Cp210xSerial(usb));
int[] scan = new int[RplidarA2.DEGREES];   // mm per whole degree, 0 = no return

if (usb.begin() && lidar.begin() && lidar.startMotor() && lidar.startScan()) {
    while (true) {
        if (lidar.poll(scan)) {
            // a full revolution is in scan
        }
    }
}
```

The library enumerates the device on its own thread; one device, no hubs. Bulk IN data is read continuously into a
4 KiB buffer, so a program that spends a few milliseconds drawing between polls loses nothing.
[`PortentaHatCarrierRplidarA2Scan`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA2Scan.java) prints each revolution to Serial and
reconnects when the lidar is unplugged. [`PortentaHatCarrierRplidarA2Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA2Radar.java)
draws the revolutions as a live radar on the MHS-3.5 display, with range rings and a tap to zoom between 1, 2, 4 and 8
metres; both are confirmed on hardware with an A2M8 at about 11 revolutions a second.
[`PortentaHatCarrierRplidarA1Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA1Radar.java) is the same radar for an RPLIDAR A1 (the
development kit's A1M1-R1, later labelled A1M8-R1). The A1 has no PWM motor command: `RplidarA1` switches the motor with
the adapter's DTR line where the adapter wires it there, and an adapter that ties the motor on keeps it turning. It is
not yet confirmed on hardware: the A1M1-R1 tested so far powers up and spins but never answers on its serial line.

<img src="../../images/usb/rplidar-s2.png" alt="RPLIDAR S2 360-degree laser scanner" width="240">

[`PortentaHatCarrierRplidarS2Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarS2Radar.java)
is the same radar for an RPLIDAR S2 (S2M1), with ranges up to 30 metres. The S2 talks at 1,000,000 baud and has no
motor command: its motor spins up when a scan starts and stops with `stop()`. `RplidarS2.startScan()` asks the lidar
for its typical scan mode with `GET_LIDAR_CONF` and starts it; on the S2 that is DenseBoost, 32,000 samples a second
in 84-byte capsules of 40 distances, about 67 KB a second, which the driver decodes into the same 360-entry array,
keeping the nearest return of each degree. Confirmed on hardware with an S2M1 (model 0x71, firmware 1.2) at 10
revolutions a second and about 3,200 samples per revolution. An S2 that reports a protection stop
(`HEALTH_ERROR`) on power-up scans after a `reset()`, which the example does.

##### Draw on the MHS-3.5 display

The MHS-3.5-inch display is a 480 × 320 TFT with an ILI9486 controller and a resistive XPT2046 touch panel. It is a HAT,
so it plugs onto the carrier's header. `Mhs35TftDisplay` takes the carrier and draws in RGB565 colors:

```java
Mhs35TftDisplay tft = new Mhs35TftDisplay(new PortentaHatCarrier());
tft.setRotation(Mhs35TftDisplay.LANDSCAPE);
tft.fillScreen(Display.BLACK);
tft.setCursor(10, 10);
tft.setTextColor(Display.WHITE, Display.BLACK);
tft.print("Hello, Juno");

while (true) {
    if (tft.readTouch()) {
        tft.fillCircle(tft.touchX(), tft.touchY(), 3, Display.WHITE);
    }
}
```

The display is write-only: it cannot be read back, and its backlight stays on whenever the board has power. Create one
instance at startup and reuse it.
