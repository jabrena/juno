---
title: "Keyboard"
description: "Keyboard: the M5Stack Cardputer's built-in keyboard through MCU.getKeyboard(), polled without allocation."
layout: page
---

`MCU.getKeyboard()` returns the M5Stack Cardputer's built-in keyboard; the compiler rejects it on every other board.
Call `begin()` once, then `update()` in the main loop. `isChanged()` reports that the set of pressed keys changed
during that update, and `keyCount()` and `keyAt(index)` read the keys held down now:

```java
Keyboard keyboard = MCU.getKeyboard();
keyboard.begin();
while (true) {
    keyboard.update();
    if (keyboard.isChanged()) {
        for (int i = 0; i < keyboard.keyCount(); i++) {
            Serial.println(keyboard.keyAt(i));
        }
    }
}
```

Keys are Unicode/ASCII character codes, plus `Keyboard.BACKSPACE`, `Keyboard.TAB` and `Keyboard.ENTER`; `keyAt`
returns `Keyboard.NONE` past the last key. `isKeyPressed(key)` checks one key directly, and `isShiftPressed()`,
`isControlPressed()`, `isAltPressed()`, `isFnPressed()` and `isOptionPressed()` read the modifiers.

[`M5CardputerKeyboard`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/keyboard/M5CardputerKeyboard.java)
shows each transition on the display and reports keys and modifiers over USB serial.
