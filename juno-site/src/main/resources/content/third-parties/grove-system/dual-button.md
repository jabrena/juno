---
title: "Dual Button"
description: "Grove Dual Button: two push buttons on one Grove digital socket, how Juno reads them, the driver API and an example."
layout: page
---

{|
<img src="../../../images/grove/grove-dual-buttons.png" alt="Grove Dual Button" width="240">

Seeed's [Grove Dual Button](https://wiki.seeedstudio.com/Grove-Dual-Button/) puts two push buttons on one Grove
digital socket, one on each signal wire. A button reads `LOW` while it is pressed and `HIGH` when it is released.
[`GroveDualButton`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/hardware/device/grove/sensors/GroveDualButton.java)
turns on the board's pull-ups on both pins and reads them, also as a two-value `SampleProvider`.

## Connect it

Plug it into a digital socket whose two wires both reach a board pin, for example `D5` on the
[Grove Base Hat](../grove-base-hat) on a Portenta H7 (`getD5()` and `getD6()`). It works at 3.3 V and 5 V.

```text
   Hat socket D5           Grove cable        Dual Button module
  +-----------------+
  | SIG  GPIO5 (29) |---- yellow --------------- button 1
  | 2nd  GPIO6 (31) |---- white  --------------- button 2
  | VCC  3V3        |---- red    --------------- VCC
  | GND             |---- black  --------------- GND
  +-----------------+
```

## API

| Method | What it does |
|---|---|
| `GroveDualButton(button1Pin, button2Pin)`, `GroveDualButton(gpio, button1Pin, button2Pin)` | Creates the driver once, at startup, on the socket's first and second wires, and configures both as inputs with pull-ups. |
| `getButton1()`, `getButton2()` | The `Button` on the socket's first (yellow) and second (white) wire, created once. Each answers `isPressed()` (held down now) and `wasPressed()` (went down since the last call): the same `Button` interface `MCU.getButtons()` returns for a board's own buttons. |
| `fetchSample(sample, offset)` | Writes 1 for pressed and 0 for released: button 1, then button 2. |

## Example

```java
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.grove.GroveBaseHat;
import io.github.jabrena.juno.hardware.device.grove.sensors.GroveDualButton;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

public final class PortentaGroveHatDualButton {
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        GroveBaseHat hat = new GroveBaseHat(new PortentaHatCarrier());
        GroveDualButton dualButton = new GroveDualButton(hat.getD5(), hat.getD6());
        Button button1 = dualButton.getButton1();
        Button button2 = dualButton.getButton2();

        while (true) {
            Serial.print("button 1: ");
            Serial.print(button1.isPressed() ? "pressed " : "released");
            Serial.print("  button 2: ");
            Serial.println(button2.isPressed() ? "pressed" : "released");
            Delay.millis(500);
        }
    }
}
```

The full example, which prints a line whenever a button changes, is [`PortentaGroveHatDualButton`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/grove/sensors/PortentaGroveHatDualButton.java).
|}
