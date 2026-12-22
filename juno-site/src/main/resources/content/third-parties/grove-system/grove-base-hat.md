---
title: "Grove Base Hat for Raspberry Pi"
description: "Grove Base Hat for Raspberry Pi on the Portenta Hat Carrier: Grove sockets for the Portenta H7, named by GroveBaseHat."
layout: page
---

{|
Seeed's Grove adapter for the Raspberry Pi 40-pin header, used on the Portenta H7 through the
[Portenta Hat Carrier](../../raspberry-pi-hats/portenta-hat-carrier). `GroveBaseHat` names its digital and PWM sockets and hands on the I2C bus and serial port behind its I2C and UART sockets.

<img src="../../../images/hats/hat-grove.png" alt="Grove Base Hat for Raspberry Pi" width="320">

## Sockets

The [Grove Base Hat for Raspberry Pi](https://wiki.seeedstudio.com/Grove_Base_Hat_for_Raspberry_Pi/) plugs into the
carrier's 40-pin header (J5), pin 1 on pin 1. A digital socket's label is the Raspberry Pi GPIO number of its `SIG`
wire: `D5` is GPIO5, header pin 29. The carrier routes each header pin to a Portenta pin, and
[`GroveBaseHat`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/hardware/device/grove/GroveBaseHat.java)
resolves it. Every socket takes 3.3 V.

The hat seen from above, 40-pin header at the top. Sockets marked `*` have a getter; the others are not reachable
from Juno yet.

```text
+-[ 1 o o o o o o o o o o o o o o o o o o o o 39 ]---------------------+
|  PWM *     D5 *      D16 *     D18       A0        A2               |
|  [12  ]    [5   ]    [16  ]    [18  ]    [A0  ]    [A2  ]           |
|  [13  ]    [6   ]    [17  ]    [19  ]    [A1  ]    [A3  ]           |
|  [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]           |
|  [GND ]    [GND ]    [GND ]    [GND ]    [GND ]    [GND ]           |
|                                                                     |
|  UART *    D22 *     D24 *     D26 *     A4        A6               |
|  [RX  ]    [22  ]    [24  ]    [26  ]    [A4  ]    [A6  ]           |
|  [TX  ]    [23  ]    [25  ]    [27  ]    [A5  ]    [A7  ]           |
|  [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]    [3V3 ]           |
|  [GND ]    [GND ]    [GND ]    [GND ]    [GND ]    [GND ]           |
|                                                                     |
|            I2C *     I2C *     I2C *          SWD  3V3 10 9 11 GND  |
|            [SCL ]    [SCL ]    [SCL ]              3V3 RST DIO CLK  |
|            [SDA ]    [SDA ]    [SDA ]                               |
|            [3V3 ]    [3V3 ]    [3V3 ]                               |
|            [GND ]    [GND ]    [GND ]                               |
+---------------------------------------------------------------------+
```

How the boards stack, side view. The MHS-3.5 display uses the same header, so the two hats do not stack together.

```text
              Grove module (e.g. Temperature & Humidity Sensor v1.2, DHT11)
                     |  4-wire Grove cable
                     v
  +--[ D5 ]------------------------------------------+   Grove Base Hat for Raspberry Pi
  +=====================||||||||||||||||||||=========+   2x20 female header
                        ||||||||||||||||||||
  +=====================||||||||||||||||||||=========+   J5: Raspberry Pi 40-pin header
  |  Portenta Hat Carrier (ASX00049)                 |
  |        +---------------------------+             |
  |        |  Portenta H7 (J1/J2, HD)  |   [USB-C]   |
  |        +---------------------------+             |
  +--------------------------------------------------+
```

| Socket | `GroveBaseHat` getter | Header pin | Carrier net | Portenta pin | Second wire |
|---|---|---|---|---|---|
| PWM | `getPwm()` | 32 | TX1 | D14, PA9, `Serial1` TX (raw index 14) | GPIO13, pin 33, D2 |
| D5 | `getD5()` | 29 | RX1 | D13, PA10, `Serial1` RX | GPIO6, pin 31, D3 |
| D16 | `getD16()` | 36 | PWM5 | D1 (PK1) | GPIO17, pin 11 |
| D22 | `getD22()` | 15 | SAI D0 | PI6 (raw index 160) | GPIO23, pin 16, PI5 |
| D24 | `getD24()` | 18 | SAI FS | PI7 (raw index 161) | GPIO25, pin 22, D5 |
| D26 | `getD26()` | 37 | PWM6 | D0 (PH15) | GPIO27, pin 13 |

| Socket | `GroveBaseHat` getter | Header pins | Portenta bus |
|---|---|---|---|
| I2C (all three) | `getI2c()` | 3 (SDA), 5 (SCL) | I2C2, the core's `Wire2` |
| UART | `getUart()` | 10 (RX), 8 (TX) | `Serial3` (PJ9/PJ8) |

Both buses belong to the carrier's header, so the hat takes them from the
[Portenta Hat Carrier](../../raspberry-pi-hats/portenta-hat-carrier)'s `getI2c()` and `getUart()`.

Not mapped yet:

- `D18`: its `SIG` is header pin 12, the carrier's I2S clock, which has no pin in the H7 core's table.
- `A0` to `A6`: the hat's own microcontroller reads them and reports the values over I2C.

## Connect the 12-bit Magnetic Rotary Position Sensor (AS5600)

The Grove [AS5600](../magnetic-rotary-position-sensor-as5600) is an I2C module: plug it into any of the three `I2C`
sockets, which share one bus.

```text
   Hat socket I2C          Grove cable        AS5600 module
  +-----------------+
  | SCL  pin 5      |---- yellow --------------- SCL
  | SDA  pin 3      |---- white  --------------- SDA
  | VCC  3V3        |---- red    --------------- VCC
  | GND             |---- black  --------------- GND
  +-----------------+
```

## Connect the Dual Button

The Grove [Dual Button](../dual-button) uses both signal wires of a digital socket. Plug it into `D5` and pass
`getD5()` and `getD6()`:

```text
   Hat socket D5           Grove cable        Dual Button module
  +-----------------+
  | SIG  GPIO5 (29) |---- yellow --------------- button 1
  | 2nd  GPIO6 (31) |---- white  --------------- button 2
  | VCC  3V3        |---- red    --------------- VCC
  | GND             |---- black  --------------- GND
  +-----------------+
```

## Connect the Temperature and Humidity Sensor v1.2

The Grove [Temperature and Humidity Sensor (DHT11)](../temperature-and-humidity-sensor-dht11) uses only `SIG`, and
works at the hat's 3.3 V. Plug its cable into `D5`:

```text
   Hat socket D5           Grove cable        DHT11 module (v1.2)
  +-----------------+
  | SIG  GPIO5 (29) |---- yellow --------------- SIG
  | 2nd  GPIO6 (31) |---- white  --------------- NC
  | VCC  3V3        |---- red    --------------- VCC
  | GND             |---- black  --------------- GND
  +-----------------+
```

## API

| Method | What it does |
|---|---|
| `GroveBaseHat(carrier)`, `GroveBaseHat()` | Creates the hat handle once, at startup, on the Portenta Hat Carrier it plugs into (`new PortentaHatCarrier()` by default). |
| `getD5()`, `getD16()`, `getD22()`, `getD24()`, `getD26()` | The Portenta pin behind each digital socket's `SIG` wire. |
| `getPwm()` | The Portenta pin behind the PWM socket's `SIG` wire. |
| `getD6()`, `getD23()`, `getD25()`, `getD13()` | The second wire of the `D5`, `D22`, `D24` and `PWM` sockets, for a two-signal module such as `GroveDualButton`. |
| `getI2c()` | The I2C bus behind the three I2C sockets (`Wire2`), for an I2C driver such as `GroveAs5600`. |
| `getUart()` | The serial port behind the UART socket (`Serial3`); call its `begin(baud)` before use. |

## Example

```java
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveDht11;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

public final class PortentaGroveHatDht11 {
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveDht11 dht11 = new GroveDht11(hat.getD5());
        float[] sample = new float[dht11.sampleSize()];

        while (true) {
            dht11.fetchSample(sample, 0);
            // A failed read leaves NaN, the only value not equal to itself.
            if (sample[0] == sample[0]) {
                Serial.print("DHT11 temperature C: ");
                Serial.print((int) sample[0]);
                Serial.print("  humidity %: ");
                Serial.println((int) (sample[1] * 100f + 0.5f));
            } else {
                Serial.println("DHT11 read failed");
            }
            Delay.millis(2000);
        }
    }
}
```

The full example is [`PortentaGroveHatDht11`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/sensors/PortentaGroveHatDht11.java).
Build and flash it with:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.device.grove.sensors.PortentaGroveHatDht11 \
  -Djuno.board=arduino-portenta-h7 -Djuno.port=<PORT>
```
|}
