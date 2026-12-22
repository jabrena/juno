---
title: "Images"
description: "Images: pre-rendered pictures for the TFT Touch Shield, drawn from flash without allocation."
layout: page
---

`util.image` holds pictures pre-rendered for the [TFT Touch Shield](../../../third-parties/arduino-shields/tft-touch-shield):
the Java logo (`JavaLogoImage`) and the Arduino UNO, Arduino Nano ESP32 and M5Stack Cardputer boards
(`ArduinoUnoBoardImage`, `ArduinoNanoEsp32Image`, `M5StackCardputerImage`). Each one stores a palette of RGB565
colors and run-length rows in flash and implements `Drawable`, so drawing it allocates nothing:

```java
TftTouchShield tft = new TftTouchShield();
JavaLogoImage logo = new JavaLogoImage(tft);
tft.fillScreen(Display.WHITE);
logo.draw();
```

`Drawable` has `getWidth()`, `getHeight()` and `draw()`, plus a `draw(left, top, right, bottom)` that redraws only
the part inside a clip rectangle. The classes are
generated from PNG files, so they are regenerated rather than edited by hand.
[`JavaLogoTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/JavaLogoTFT.java)
draws the Java logo centered on the shield.
