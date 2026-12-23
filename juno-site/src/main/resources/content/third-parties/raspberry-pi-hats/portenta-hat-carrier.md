---
title: "Portenta Hat Carrier"
description: "Arduino Portenta Hat Carrier: a carrier for the Portenta H7 with a Raspberry Pi header for HATs, a microSD slot and a USB-A host socket."
layout: page
---

{|
Arduino's carrier for the Portenta H7 (ASX00049). It adds a 40-pin Raspberry Pi header for HATs, a microSD slot of its own and a USB-A host socket. `PortentaHatCarrier` names the header pins, the slot and the socket. Two HATs plug onto the header: the [MHS-3.5 TFT display](../mhs-35-tft-display), a 480 × 320 touch display, and the [Grove Base Hat for Raspberry Pi](../../grove-system/grove-base-hat), whose Grove sockets `GroveBaseHat` names. The [Portenta H7](../../../boards/arduino/arduino-portenta-h7#portenta-hat-carrier) page has the pin map.

<img src="../../../images/shields/portenta-hat-carrier.png" alt="Arduino Portenta Hat Carrier" width="280">

## API

| Method | What it does |
|---|---|
| `getSdCard()` | The carrier's own microSD slot, on the H7's SDMMC2 bus. Its `begin()` mounts the card. |
| `getUsbHost()` | The USB-A socket: the H7's full-speed USB port in host mode, a `UsbHost` for `Cp210xSerial` and the RPLIDAR drivers (A1, A2 and S2). Needs `arduino-cli lib install Arduino_USBHostMbed5`. |
| `getLcdChipSelect()`, `getLcdDataCommand()`, `getLcdReset()` | The header pins for a HAT display: chip select (D7), data/command (PI7) and reset (D5). |
| `getTouchChipSelect()` | The header pin for the touch controller's chip select (D4). |
| `getI2c()` | The I2C bus on header pins 3 and 5: the H7's I2C2, the core's `Wire2`. |
| `getUart()` | The serial port on header pins 8 and 10: the H7's `Serial3`. |

## Example

[`PortentaHatCarrierRplidarA2Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA2Radar.java) uses both the USB-A socket and the [MHS-3.5 TFT display](../mhs-35-tft-display): it reads an RPLIDAR through `getUsbHost()` and draws its revolutions as a live radar.
|}
