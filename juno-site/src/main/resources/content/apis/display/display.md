---
title: "Display"
description: "Display: the Display interface, with RGB565 colors, shapes and text, and where each board's display comes from."
layout: page
---

`Display` is the drawing interface every Juno screen implements. Colors are 16-bit RGB565: the interface names
`BLACK`, `WHITE`, `RED`, `GREEN`, `BLUE`, `YELLOW`, `CYAN` and `MAGENTA`, and `Display.color(red, green, blue)`
packs any other color from 8-bit channels. A one-color display lights a pixel for every color other than `BLACK`, so
the same palette works everywhere. Coordinates outside the screen are ignored; `width()` and `height()` give its size
for the current rotation.

## Built-in displays

These boards have a screen of their own, and `MCU.getDisplay()` returns it. The compiler rejects `MCU.getDisplay()` on
a board without a display.

| Board | Size | Colors |
|---|---|---|
| M5Stack Cardputer | 240 × 135 | RGB565 |
| M5Stack Chain Captain | 240 × 240 | RGB565 |
| M5Stack CoreP4X | 480 × 480 | RGB565 |
| LILYGO T-Display-S3 | 320 × 170 | RGB565 |
| UNO R4 WiFi: the [LED matrix](#led-matrix) | 12 × 8 | One color |

### LED matrix

On the UNO R4 WiFi, `MCU.getDisplay()` returns the built-in LED matrix as a `Display`: 12 pixels wide,
8 high, one color. Any color other than `BLACK` lights a pixel. Drawing changes a small buffer, and `flush()` sends it
to the matrix, so a program draws a whole frame and then flushes once:

```java
Display matrix = MCU.getDisplay();
matrix.fillScreen(Display.BLACK);
matrix.drawRect(0, 0, matrix.width(), matrix.height(), Display.WHITE);
matrix.flush();
```

Text is one line of 6 × 8 cells, the only size that fits the 8 rows: `setTextSize` is accepted and ignored, and text
past the right edge is clipped, not wrapped. Moving the cursor one column to the left each frame scrolls a message:
[`LedMatrixScrollingText`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/led/LedMatrixScrollingText.java)
scrolls "Juno, Java for Microcontrollers" across the matrix, and
[`LedMatrixHeart`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/led/LedMatrixHeart.java) draws a heart.
Only the matrix operations reach the board's `Arduino_LED_Matrix` library; the drawing itself is plain Java over the
buffer, so a unit test can draw into it without the board.

## External displays

A shield, hat or Grove module adds a screen to a board, and its class implements `Display` too.

| Class | Hardware | Size | Colors |
|---|---|---|---|
| [`TftTouchShield`](../../../third-parties/arduino-shields/tft-touch-shield) | Arduino shield | 240 × 320, or 320 × 240 rotated | RGB565 |
| [`Mhs35TftDisplay`](../../../third-parties/raspberry-pi-hats/mhs-35-tft-display) | Raspberry Pi hat on the Portenta Hat Carrier | 480 × 320 | RGB565 |
| [`GroveOledSsd1315`](../../../third-parties/grove-system/oled-ssd1315) | Grove module | 128 × 64 | One color |

## Drawing

| Methods | What they do |
|---|---|
| `fillScreen`, `drawPixel`, `fillRect`, `drawRect` | Fill the screen, set one pixel, fill or outline a rectangle. |
| `drawHorizontalLine`, `drawVerticalLine` | Straight lines. |
| `fillCircle`, `drawCircle` | Filled and outlined circles. |
| `setCursor`, `setTextColor`, `setTextSize`, `print`, `println` | Text, scaled by whole numbers. The shields, the OLED and the LED matrix use Juno's 5 × 7 font; the board panels use their display library's font. |
| `flush` | Shows the drawing so far on a buffered display, such as the LED matrix; it does nothing on the others. |

```java
Display display = MCU.getDisplay();
display.fillScreen(Display.BLACK);
display.fillCircle(display.width() / 2, display.height() / 2, 20, Display.GREEN);
display.setCursor(8, 8);
display.setTextColor(Display.WHITE, Display.BLACK);
display.setTextSize(2);
display.println("Hello, Juno");
display.flush();
```

[`M5CardputerDisplay`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/M5CardputerDisplay.java)
draws colored shapes and text on the Cardputer. Take the display once at startup and pass it to every class that
draws: the [MVC](../../utils/mvc) views, [QR codes](../../utils/qr-codes) and the board-specific examples all take a `Display`.
