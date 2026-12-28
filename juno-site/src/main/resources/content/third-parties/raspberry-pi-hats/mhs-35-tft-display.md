---
title: "MHS-3.5 TFT display"
description: "The MHS-3.5 Raspberry Pi display: a 480 × 320 TFT with resistive touch, driven by Mhs35TftDisplay on the Portenta Hat Carrier."
layout: page
---

{|
A 3.5-inch Raspberry Pi HAT: a 480 × 320 TFT with an ILI9486 controller and a resistive XPT2046 touch panel. The controller sits behind an SPI-to-parallel bridge, so every command and pixel is a 16-bit word on the SPI bus and the display cannot be read back. It plugs onto the 40-pin header of the [Portenta Hat Carrier](../portenta-hat-carrier), and `Mhs35TftDisplay` drives it through the carrier's pins and `MCU.getSpi()`. It implements `Display` and [`TouchScreen`](../../../apis/input/touch), so code written for the [TFT Touch Shield](../../arduino-shields/tft-touch-shield) runs on it too.

<img src="../../../images/hats/hat-mhs35.png" alt="MHS-3.5 TFT display" width="280">

## API

| Method | What it does |
|---|---|
| `Mhs35TftDisplay(carrier)` | Creates the display on the carrier's header, with the SPI bus from `MCU.getSpi()`. Create one at startup and pass it to every class that draws. |
| `setRotation(value)`, `fillScreen(color)`, `fillRect(...)`, `fillCircle(...)` | Drawing, as on the TFT Touch Shield. `LANDSCAPE`, the default, is 480 × 320. |
| `setCursor(x, y)`, `setTextColor(foreground, background)`, `print(...)`, `println(...)` | Text on the display. |
| `readTouch()`, `touchX()`, `touchY()` | Touch input on the resistive panel, in the display's coordinates. |
| `fitLogicalSize(...)` | Lets a program laid out for a smaller screen, such as 320 × 240, keep its own coordinates: the display scales them up to fill the panel, and touches arrive in them too. |

Pixels are 16-bit RGB565. A full-screen fill sends 307,200 bytes, so it takes a noticeable fraction of a second; small rectangles and text are quick. The driver does not switch the backlight, which stays on whenever the board has power.

## Example

```java
import io.github.jabrena.juno.hardware.device.carrier.PortentaHatCarrier;
import io.github.jabrena.juno.hardware.device.tft.Mhs35TftDisplay;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.util.Delay;

public final class Mhs35Hello {
    public static void main(String[] args) {
        Mhs35TftDisplay tft = new Mhs35TftDisplay(new PortentaHatCarrier());
        tft.setRotation(Mhs35TftDisplay.LANDSCAPE);
        tft.fillScreen(Display.BLACK);
        tft.setCursor(10, 10);
        tft.setTextColor(Display.WHITE, Display.BLACK);
        tft.print("Hello, Juno");

        while (true) {
            if (tft.readTouch()) {
                tft.fillCircle(tft.touchX(), tft.touchY(), 3, Display.WHITE);
            }
            Delay.millis(20);
        }
    }
}
```

[`BouncingTrianglesTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/BouncingTrianglesTFT.java) is the typical first demo for the display, and [`PortentaHatCarrierRplidarA2Radar`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/lidar/PortentaHatCarrierRplidarA2Radar.java) draws an RPLIDAR's revolutions on it as a live radar.
|}
