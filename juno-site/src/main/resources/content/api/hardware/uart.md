---
title: "UART"
description: "UART: a hardware serial port on a carrier's, hat's or shield's RX and TX pins, separate from the USB console."
layout: page
---

`Uart` is a hardware serial port: bytes in and out over RX and TX pins, apart from the USB console that
[Serial](../../observability/serial) prints to. It connects modules that speak serial, such as a LoRa radio or a GPS.
The carrier, hat or shield that owns the socket gives the port through its `getUart()`:

| Where the port comes from | Pins |
|---|---|
| [`PortentaHatCarrier`](../../../third-parties/raspberry-pi-hats/portenta-hat-carrier) | Header pins 8 (TX) and 10 (RX), the H7's `Serial3` |
| `GroveBaseHat` | The hat's UART socket, also the H7's `Serial3` |
| `NanoConnectorCarrier` | D0 (RX) and D1 (TX), `Serial1` |
| `GroveBaseShield` | The shield's UART socket on D0 and D1; on the UNO R3 these are shared with the USB console |

Call `begin(baud)` once with the module's baud rate (eight data bits, no parity, one stop bit). Every operation
allocates nothing, and a unit test passes `mock(Uart.class)`.

| Methods | What they do |
|---|---|
| `begin(baud)` | Opens the port. |
| `available()` | The number of received bytes waiting. |
| `read()` | The next byte, `0..255`, or `-1` when none is waiting. |
| `write(value)`, `write(data, length)` | Sends one byte, or the first `length` bytes of a caller-owned buffer. |

[`PortentaGroveHatLora`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/radio/PortentaGroveHatLora.java)
drives a Grove LoRa radio through `hat.getUart()`.
