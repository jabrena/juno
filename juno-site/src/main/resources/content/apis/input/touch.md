---
title: "Touch"
description: "Touch: TouchScreen reads a touch panel in the coordinates of the display it covers."
layout: page
---

`TouchScreen` is a touch panel. `readTouch()` samples it and returns whether it is pressed; when it is, `touchX()` and
`touchY()` hold the point. The coordinates are in the same frame as the display's `width()` and `height()` for its
current rotation, so a control drawn on the display can be hit-tested without conversion.

Two displays implement it together with `Display`: the ELEGOO 2.8" [TFT Touch Shield](../../../third-parties/arduino-shields/tft-touch-shield)
(`TftTouchShield`) and the [MHS-3.5 display](../../../third-parties/raspberry-pi-hats/mhs-35-tft-display) on the Portenta Hat Carrier
(`Mhs35TftDisplay`).

The M5Stack CoreP4X's own display has a touch panel too: `MCU.getTouchScreen()` returns it as a `MultiTouchScreen`, a
`TouchScreen` that also reports up to five fingers, with `touchCount()`, `touchX(finger)` and `touchY(finger)`.
[`CoreP4xTouchPaint`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/CoreP4xTouchPaint.java) paints with one color per finger.

```java
TftTouchShield tft = new TftTouchShield();
while (true) {
    if (tft.readTouch()) {
        tft.fillRect(tft.touchX() - 2, tft.touchY() - 2, 4, 4, Display.WHITE);
    }
}
```

[`TouchPaintTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/TouchPaintTFT.java)
is a small finger-paint program. A program that depends on `TouchScreen` rather than on a shield, as the
[MVC](../../utils/mvc) `ViewRouter` does, runs with either display, and a unit test passes a `mock(TouchScreen.class)`.
