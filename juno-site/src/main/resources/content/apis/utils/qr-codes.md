---
title: "QR codes"
description: "QR codes: QrCode encodes text, URLs and Wi-Fi join payloads on the board and draws them on any Display."
layout: page
---

`QrCode` encodes a QR code on the board and draws it on any [`Display`](../../display/display). It encodes text, a URL
or the Wi-Fi join payload phone cameras recognize, choosing the smallest symbol from version 1 (21 × 21 modules) to
version 10 (57 × 57). An instance owns every buffer it needs, about 1.9 KB, allocated once by its constructor: create
it at startup and reuse it, because encoding and drawing allocate nothing.

```java
QrCode qr = new QrCode();
if (qr.encodeText("https://jabrena.github.io/juno/", QrErrorCorrection.MEDIUM)) {
    qr.draw(display, 0, 0, qr.scaleToFit(display.height()));
}
```

| Method | What it does |
|---|---|
| `encodeText(text, level)`, `encode(bytes, length, level)` | Encodes text or bytes; returns `false` when they do not fit. |
| `encodeWifi(ssid, password, level)` | Encodes a Wi-Fi network that a phone camera offers to join. |
| `scaleToFit(pixels)`, `pixelSize(scale)` | The largest whole scale that fits a space, and the drawn size at a scale. |
| `draw(display, x, y, scale)` | Draws the symbol, black on white, or in two colors of your choice with the longer overload. |
| `size()`, `isDark(x, y)`, `version()` | The symbol's modules, for drawing it some other way. |

`QrErrorCorrection` sets how much damage the code survives: `LOW`, `MEDIUM`, `QUARTILE` or `HIGH`. A higher level
needs a larger symbol for the same payload.
[`CardputerWifiQrProvisioning`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/qr/CardputerWifiQrProvisioning.java)
shows the Cardputer's setup access point as a QR code: scanning it joins the phone to the board, which then asks for the
home network's password.
