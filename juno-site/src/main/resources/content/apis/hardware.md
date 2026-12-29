---
title: "Hardware"
description: "Hardware: Gpio drives the pins, I2C and UART talk to devices, Delay pauses a program, Clock reads the board's timer, and Reboot restarts it."
layout: page
---

Gpio drives and reads the board's pins. I2C and UART talk to sensors and modules over a bus or a serial port. Delay pauses a program for a fixed time. Clock reads the board's timer for measuring intervals. Reboot restarts the board.

| API | What it provides | Complete example |
|---|---|---|
| [Gpio](gpio) | Driving and reading the board's pins, with `DigitalOutput` and the Blink example. | [`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) |
| [I2C](i2c) | Register and raw access to devices on the board's I2C bus or a carrier's. | [`I2cScanner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/i2c/I2cScanner.java) |
| [UART](uart) | A hardware serial port on a carrier's, hat's or shield's RX and TX pins. | [`PortentaGroveHatLora`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/radio/PortentaGroveHatLora.java) |
| [Delay](delay) | Pausing a program for a fixed time with `Delay.millis`, `Delay.micros` and `Delay.seconds`. | [`Blink`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/gpio/Blink.java) |
| [Clock](clock) | The board's monotonic millisecond and microsecond timer, for measuring intervals. | [`RandomNumbers`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/RandomNumbers.java) |
| [Reboot](reboot) | Restarting the board with `MCU.reboot`. | [`Reboot`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/Reboot.java) |
