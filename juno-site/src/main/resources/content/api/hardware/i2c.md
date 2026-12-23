---
title: "I2C"
description: "I2C: register and raw access to devices on the board's I2C bus, through MCU.getI2c() or a carrier's bus."
layout: page
---

`I2c` talks to devices on an I2C bus: sensors, displays, motor drivers and secure elements. `MCU.getI2c()` is the
board's own bus (Arduino's `Wire`, on the SDA and SCL pins). A carrier, hat or shield whose I2C socket uses another
bus gives that bus through its own `getI2c()`:
[`PortentaHatCarrier`](../../../third-parties/raspberry-pi-hats/portenta-hat-carrier), `NanoConnectorCarrier`,
`GroveBaseHat` and `GroveBaseShield`. Addresses are 7-bit device addresses. Get the bus once, at startup, and pass it
to the drivers that need it; a unit test passes `mock(I2c.class)`.

| Methods | What they do |
|---|---|
| `begin()` | Starts the bus as a controller at 100 kHz. |
| `writeRegister(address, register, value)` | Writes one byte to a device register. |
| `readRegister(address, register)` | Reads one byte, `0..255`, or `-1` when the device does not answer. |
| `readRegister16(address, register)` | Reads two bytes as a little-endian value, or `-1`. |
| `write(address, data, length)`, `read(address, buffer, length)` | Raw transfers with no register address, into and out of caller-owned buffers; `-1` when the device does not answer. |

```java
I2c i2c = MCU.getI2c();
i2c.begin();
for (int address = 1; address <= 127; address++) {
    if (i2c.readRegister(address, 0) >= 0) {
        Serial.println(address);
    }
}
```

[`I2cScanner`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/i2c/I2cScanner.java)
prints the address of every device that answers on the board's bus.
