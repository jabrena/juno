---
title: "JoyStick Shield V1.A"
description: "JoyStick Shield V1.A: a two-axis analog thumbstick that clicks, and six buttons A to F, driven by JoystickShield."
layout: page
---

{|
A two-axis analog thumbstick on A0 (X) and A1 (Y) that also clicks (K, on D8), four large buttons A to D on D2 to D5, and two small buttons E and F on D6 and D7. `JoystickShield` needs no library. Set the shield's `3V3/5V` switch to `5V` on an UNO, so the axes span the whole ADC range.

<img src="../../../images/shields/shield-joystick.png" alt="JoyStick Shield V1.A" width="280">

## API

| Method | What it does |
|---|---|
| `readX()`, `readY()` | The thumbstick position as a raw ADC reading: about the middle at rest, higher to the right and up. |
| `getButtonA()` … `getButtonF()` | Buttons A to F as a `Button`: `isPressed()` while held, `wasPressed()` once per press. |
| `getJoystickButton()` | The thumbstick pressed down (K), as a `Button`. |

## Example

```java
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.device.joystick.JoystickShield;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

public final class JoystickExample {
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        JoystickShield joystick = new JoystickShield();
        Button buttonA = joystick.getButtonA();

        while (true) {
            if (buttonA.wasPressed()) {
                Serial.println("Button A pressed");
            }
            Serial.print("x=");
            Serial.print(joystick.readX());
            Serial.print(" y=");
            Serial.println(joystick.readY());
            Delay.millis(200);
        }
    }
}
```

[`JoystickShieldDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/joystick/JoystickShieldDemo.java) reports every button, A to F and K, and the stick's direction over Serial.
|}
