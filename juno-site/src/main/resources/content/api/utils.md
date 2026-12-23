---
title: "Utils"
description: "Utils: MVC structures a multi-screen app, QrCode draws QR codes on any display, and util.image holds pre-rendered pictures."
layout: page
---

MVC is for multi-screen apps: a model, views, a navigator and a router from `util.mvc`, so each screen stays separate from the logic that drives it. QR codes encodes text, URLs and Wi-Fi join payloads on the board and draws them on any display. Images are pictures pre-rendered for the TFT Touch Shield, drawn from flash.

| API | What it provides | Complete example |
|---|---|---|
| [MVC](mvc) | Organizing a multi-screen app with a model, views, a navigator and a router from `util.mvc`. | [`MailboxCardputer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/mailbox/client/MailboxCardputer.java) |
| [QR codes](qr-codes) | `QrCode`: encodes text, URLs and Wi-Fi join payloads on the board and draws them on any `Display`, without allocating. | [`CardputerWifiQrProvisioning`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/qr/CardputerWifiQrProvisioning.java) |
| [Images](images) | `util.image`: the Java logo and board pictures for the TFT Touch Shield, as run-length `Drawable`s. | [`JavaLogoTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/tft/JavaLogoTFT.java) |
