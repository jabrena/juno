---
title: "Display"
description: "Display: one drawing interface for the board panels, the UNO R4's LED matrix, the TFT shield, the MHS-3.5 hat and the Grove OLED."
layout: page
---

Every screen Juno drives implements the same `Display` interface: the color panels of the M5Stack and LILYGO boards,
the UNO R4 WiFi's LED matrix, the TFT Touch Shield, the MHS-3.5 hat and the Grove OLED. A program that draws on a
`Display` runs on any of them, and a unit test passes a `mock(Display.class)`.

| API | What it provides | Complete example |
|---|---|---|
| [Display](display) | `Display`: RGB565 colors, pixels, lines, rectangles, circles and text, where each board's display comes from, and the UNO R4 WiFi's 12 × 8 LED matrix, which shows a frame on `flush()`. | [`M5CardputerDisplay`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/M5CardputerDisplay.java) |
