---
title: "Buttons"
description: "Buttons: the board's own push buttons through MCU.getButtons(), polled without allocation."
layout: page
---

`MCU.getButtons()` returns the board's own push buttons as an array of `Button`, in the board's order. The array and
its buttons are created once, so every call returns the same ones, and a board without buttons returns an empty array.

| Board | Buttons, in order |
|---|---|
| M5Stack Chain Captain | PREV, OK, NEXT |
| LILYGO T-Display-S3 | BOOT (GPIO0), KEY (GPIO14) |

`isPressed()` answers whether a button is held down now. `wasPressed()` answers whether it went down since that method
last asked, so a program reacts once per press however long the button is held. Call it at least once per loop
iteration so no press is missed:

```java
Button[] buttons = MCU.getButtons();
while (true) {
    if (buttons[0].wasPressed()) {
        Serial.println("PREV");
    }
    Delay.millis(10);
}
```

[`ChainCaptainButtonsSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainButtonsSpeaker.java)
plays a different tone for each of the Chain Captain's buttons.

A button on any other pin, wired to ground, is a `GpioButton`: `new GpioButton(MCU.getGpio(), pin)` turns on the pin's
pull-up and implements the same `Button` interface, so code written against `Button` runs with either. Unit tests pass
a `mock(Button.class)`.
