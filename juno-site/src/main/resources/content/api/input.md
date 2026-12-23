---
title: "Input"
description: "Input: the board's own push buttons, the Cardputer's keyboard and the touch panels of the TFT displays."
layout: page
---

Buttons are the push buttons on the board itself. Keyboard is the Cardputer's built-in keyboard. Touch reads the panel
of a touch display, in the display's own coordinates. Every input is polled from the main loop and allocates nothing.

| API | What it provides | Complete example |
|---|---|---|
| [Buttons](buttons) | `MCU.getButtons()`: the board's push buttons, with `isPressed()` and once-per-press `wasPressed()`. | [`ChainCaptainButtonsSpeaker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/m5stack/ChainCaptainButtonsSpeaker.java) |
| [Keyboard](keyboard) | `MCU.getKeyboard()`: the keys and modifiers held down on the Cardputer's keyboard. | [`M5CardputerKeyboard`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/keyboard/M5CardputerKeyboard.java) |
| [Touch](touch) | `TouchScreen`: touch coordinates in the frame of the display the panel covers. | [`TouchPaintTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/TouchPaintTFT.java) |
