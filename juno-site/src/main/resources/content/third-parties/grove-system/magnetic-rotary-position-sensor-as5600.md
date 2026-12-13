---
title: "12-bit Magnetic Rotary Position Sensor (AS5600)"
description: "Grove 12-bit Magnetic Rotary Position Sensor (AS5600): how Juno reads it over I2C, its CW/CCW switch, its driver API and an example."
layout: page
---

{|
<img src="../../../images/grove/grove-as5600.png" alt="Grove 12-bit Magnetic Rotary Position Sensor (AS5600)" width="240">

Seeed's [Grove 12-bit Magnetic Rotary Position Sensor](https://wiki.seeedstudio.com/Grove-12-bit-Magnetic-Rotary-Position-Sensor-AS5600/)
measures the angle of a diametrically magnetized disc held over its AS5600 chip, in 4096 steps per turn, over I2C at
address `0x36`. [`GroveAs5600`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/hardware/device/grove/sensors/GroveAs5600.java)
reads it, as a `SampleProvider` (degrees) and an `Encoder` (degrees turned across full turns).

## Connect it

Plug it into an I2C socket, for example one of the [Grove Base Hat](../grove-base-hat)'s on a Portenta H7. Centre the
magnet over the chip, 0.5 to 3 mm above it; `isMagnetDetected()` and `automaticGain()` help to set the height.

## Direction: the CW/CCW switch

Which way the angle grows is set on the module by a slide switch on the chip's `DIR` pin, not in software. Seen from
the magnet's side:

```text
  Slider   DIR pin   The angle grows as the magnet turns (seen from above)
  ------   -------   -----------------------------------------------------
  CW       GND       clockwise           0 -> 90 -> 180 -> 270 -> 0, turning right
  CCW      3V3       counter-clockwise   0 -> 90 -> 180 -> 270 -> 0, turning left

  Grove AS5600 module v1.0, front:
  +--------------------------------------------------------+
  |  +-----+                                      GND  [=]  |
  |  |     |= GND                                 3V3  [=]  |
  |  |Grove|= VCC                                 PGO  [=]  |
  |  |     |= SDA      CW  ^  [|=|]  slide        SDA  [=]  |
  |  |     |= SCL          |  [| |]  switch       SCL  [=]  |
  |  +-----+          CCW  v  [|_|]               OUT  [=]  |
  |                              [o o o]  CCW/CW jumper    |
  +--------------------------------------------------------+
```

Slide the switch up for `CW` and down for `CCW`. Set it to `CCW` for the counter-clockwise-positive convention of `SampleProvider` and the robotics drives. The chip
reads `DIR` continuously, so moving the switch takes effect at once and mirrors the angle: call `resetTachoCount()`
afterwards.

## API

| Method | What it does |
|---|---|
| `GroveAs5600(i2c)` | Creates the driver once, at startup, on an I2C bus such as a Grove Base Hat's `getI2c()`, and starts that bus. |
| `isConnected()`, `status()` | Whether the sensor answers; its status bits (`MAGNET_DETECTED`, `MAGNET_TOO_WEAK`, `MAGNET_TOO_STRONG`). |
| `isMagnetDetected()`, `automaticGain()` | Whether it sees a magnet, and the gain it applies to hold the field. |
| `angle()`, `rawAngle()` | The angle, 0 to 4095, scaled or unscaled; -1 when the sensor does not answer. |
| `getDegrees()`, `fetchSample(sample, offset)` | The angle in degrees, 0 to below 360; NaN when the sensor does not answer. |
| `getTachoCount()`, `resetTachoCount()` | Degrees turned across full turns (`Encoder`); poll at least twice per half turn. |

## Example

```java
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveAs5600;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

public final class PortentaGroveHatAs5600 {
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveAs5600 encoder = new GroveAs5600(hat.getI2c());
        encoder.resetTachoCount();

        while (true) {
            Serial.print("AS5600 angle: ");
            Serial.print(encoder.angle());
            Serial.print("/4096  turned: ");
            Serial.print(encoder.getTachoCount());
            Serial.println(" deg");
            Delay.millis(500);
        }
    }
}
```

The full example is [`PortentaGroveHatAs5600`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/sensors/PortentaGroveHatAs5600.java).
|}
