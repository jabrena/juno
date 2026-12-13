---
title: "M5Stack Cardputer"
description: "Board notes for the M5Stack Cardputer and what Juno supports on it: display, keyboard, speaker, battery, microSD, Wi-Fi, USB HID and a Bluetooth keyboard."
layout: page
---

The M5Stack Cardputer is a pocket computer built around an Espressif ESP32-S3, with its own keyboard,
color display, speaker, microSD slot and battery. Its CPU is an Xtensa LX7, so Juno compiles for it
with the same Xtensa backend as the Nano ESP32. The `MCU` facade is the entry
point for its peripherals.

<img src="../../images/boards/m5stack-cardputer.png" alt="M5Stack Cardputer" width="280">

## Core specification

| Characteristic | M5Stack Cardputer |
|---|---:|
| Microcontroller | Espressif ESP32-S3 |
| CPU architecture | Dual-core 32-bit Xtensa LX7 |
| CPU clock | 240 MHz |
| Program flash | 8 MB |
| SRAM | 512 kB |
| Logic and operating voltage | 3.3 V |
| USB connector | USB-C (native USB) |
| Display | 240 × 135 pixel color |
| Built-in hardware | Keyboard, speaker, microSD slot, battery |
| Arduino CLI FQBN | `m5stack:esp32:m5stack_cardputer` |
| Juno board id | `m5stack-cardputer` |

## What Juno supports

| Feature | Status | Notes | Example |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput` | ✓ | `MCU.getGpio()` resolves portable `D*`/`A*` names and documented `G*`/`GPIO*` aliases; invalid names raise `IllegalArgumentException`. | |
| `Delay`, `Serial` | ✓ | `Serial` over the native USB port, at 115200 baud. | |
| Classes, interfaces and inheritance | ✓ | | [`Inheritance`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Inheritance.java), [`Interfaces`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/Interfaces.java) |
| `BigInteger`, `BigDecimal`, `MathContext` | ✓ | | |
| `SdCard` | ✓ | Built-in microSD slot through `MCU.getSdCard()`. | [`M5CardputerSd`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/sd/M5CardputerSd.java) |
| Wi-Fi station and access point | ✓ | `MCU.getWifi()`; credentials can come from the microSD card. | [`M5CardputerWifi`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/M5CardputerWifi.java), [`M5CardputerWifiStatusSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/M5CardputerWifiStatusSD.java) |
| SNTP clock (`LocalDateTime.now()`) | ✓ | UTC over SNTP, once Wi-Fi is up; the server can be set on the card with `sntp.host` and `sntp.port`. | [`M5CardputerSntpTime`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/udp/M5CardputerSntpTime.java) |
| `java.net.http` (HTTP and HTTPS) | ✓ | HTTPS with Mozilla's roots, or a CA the program trusts through an `SSLContext`. | [`MailboxCardputer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/mailbox/client/MailboxCardputer.java) |
| `HttpServer` / `HttpsServer` (HTTP and HTTPS) | ✓ | The JDK `com.sun.net.httpserver` API on the station address; HTTPS loads `server.crt` and `server.key` from the microSD card through an `SSLContext`. | [`CardputerHttpServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/CardputerHttpServerSD.java), [`CardputerHttpsServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/CardputerHttpsServerSD.java) |
| Email over TLS | ✓ | POP3 over implicit TLS and SMTP over implicit TLS. | [`M5CardputerPop3InboxSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/M5CardputerPop3InboxSD.java), [`M5CardputerSmtpSendTlsSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/email/M5CardputerSmtpSendTlsSD.java) |
| TCP and UDP sockets | ✓ | Network sockets use the built-in Wi-Fi radio. | [`M5SocketEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/M5SocketEcho.java), [`M5SocketDatagramEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/M5SocketDatagramEcho.java) |
| Bluetooth LE and Powered Up | ✓ | Connects to LEGO Powered Up hubs through NimBLE. | [`M5CardputerPoweredUpHubHello`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/lego/poweredup/M5CardputerPoweredUpHubHello.java), [`M5CardputerMotorEncoders`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/remote/lego/poweredup/M5CardputerMotorEncoders.java) |
| Display | ✓ | 240 × 135 RGB565 through `MCU.getDisplay()`. | [`M5CardputerDisplay`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/M5CardputerDisplay.java) |
| Keyboard | ✓ | `MCU.getKeyboard()`, polled without allocation. | [`M5CardputerKeyboard`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/keyboard/M5CardputerKeyboard.java) |
| Speaker | ✓ | `MCU.getAudio()`: `tone`, `setVolume`, `stop`. | No dedicated Cardputer example yet |
| `@Watchdog` | ✓ | ESP32-S3 task watchdog; the timeout is rounded up to whole seconds. | |
| Battery | ✓ | `MCU.getBattery()`: estimated level and voltage. | [`M5CardputerBatteryLevel`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/battery/M5CardputerBatteryLevel.java) |
| USB HID mouse | ✓ | `MCU.getMouse()` through TinyUSB; shares the USB port with `Serial`. | [`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) |
| Bluetooth LE HID keyboard | ✓ | `MCU.getBluetoothKeyboard()`: pairs with a laptop as a wireless keyboard through the core's NimBLE HID service. | [`CardputerSlideClicker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/CardputerSlideClicker.java) |
| UUIDs and double-precision math | ✓ | Hardware random UUIDs and the Xtensa double-precision math implementation. | [`UuidValues`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/UuidValues.java), [`MathFunctionsDoublePrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/MathFunctionsDoublePrecision.java) |
| Virtual threads and structured concurrency | ✓ | Virtual threads, structured task scopes and scoped values run on the dual-carrier scheduler. | [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java), [`StructuredConcurrency`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/StructuredConcurrency.java), [`ScopedValuesPrecision`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/ScopedValuesPrecision.java) |

## Features

### SD card

`MCU.getSdCard()` returns the Cardputer's built-in microSD socket. Calling `begin()` uses its standard SPI wiring: chip
select GPIO12, MOSI GPIO14, MISO GPIO39, and clock GPIO40.

```java
SdCard sd = MCU.getSdCard();
if (sd.begin()) {
    Serial.println("SD card ready");
}
```

### Wi-Fi

`MCU.getWifi()` returns the Cardputer's built-in ESP32-S3 radio. Keep the network's credentials on the
microSD card rather than in the source: put them in `application.properties` at the card's root,

```properties
wifi.ssid=your-network
wifi.password=your-password
```

then read the file with `java.util.Properties` and join the network:

```java
SdCard sd = MCU.getSdCard();
Wifi wifi = MCU.getWifi();

if (sd.begin()) {
    try (InputStream file = sd.open("application.properties")) {
        if (file != null) {
            Properties properties = new Properties();
            properties.load(file);
            wifi.begin(properties.getProperty("wifi.ssid"), properties.getProperty("wifi.password"));
        }
    }
}
while (wifi.status() != Wifi.STATUS_CONNECTED) {
    Delay.millis(1000);
}
```

[`M5CardputerWifiStatusSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/M5CardputerWifiStatusSD.java) is the complete program: it
joins the network and shows the connection status on the display.

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.net.wifi.M5CardputerWifiStatusSD
```

### Server-Sent Events

A `com.sun.net.httpserver.HttpServer` handler can stream [Server-Sent
Events](https://html.spec.whatwg.org/multipage/server-sent-events.html) to a browser's `EventSource`.
`EventStreamWriter` writes the `event:`, `id:`, `retry:` and `data:` fields straight into the response body from
caller-owned scratch. `send()` ends the event and flushes it, so each event leaves the board as soon as it is
complete and the writer allocates nothing per event:

```java
private static final EventStreamWriter EVENTS = new EventStreamWriter();

private static void events(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().set("Content-Type", EventStreamWriter.CONTENT_TYPE);
    exchange.sendResponseHeaders(200, 0);
    try (OutputStream body = exchange.getResponseBody()) {
        EVENTS.open(body).retry(2000);
        while (true) {
            EVENTS.event("uptime").data(clock.millis() / 1000).send();
            Delay.millis(1000);
        }
    }
}
```

Each open stream holds one of the server's two workers until the browser leaves. The next `send()` after that throws
an `IOException`, which ends the handler.

`BoardMemory` measures both halves of the zero-allocation claim on the board:

- `arenaAllocatedBytes()` counts every byte handed out since boot. Two equal readings mean nothing in the whole
  program allocated in between.
- `arenaLiveBytes()` collects and returns the bytes still reachable. Read at the same point of a repeated cycle, a
  value that stays put shows that the cycle leaks nothing.

[`CardputerServerSentEvents`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/CardputerServerSentEvents.java)
joins the network stored as `wifi.ssid`/`wifi.password` in the secret store. It then streams the uptime, the battery
level and every key typed on the keyboard to a page served from the board. Every second it also sends the bytes
allocated since the stream started, which stays at 0. After each browser disconnects, it prints the live bytes,
which return to the same value.

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.net.http.CardputerServerSentEvents -Djuno.board=m5stack-cardputer
```

### Display

`MCU.getDisplay()` returns the Cardputer's 240 by 135 pixel color display. Colors use RGB565 values, with common colors
available as constants and `Display.color(red, green, blue)` for custom colors. Call `begin()` once before drawing.

```java
Display display = MCU.getDisplay();
display.begin();
display.fillScreen(Display.BLACK);
display.fillRect(8, 8, display.width() - 16, 4, Display.BLUE);
display.setCursor(12, 24);
display.setTextColor(Display.GREEN, Display.BLACK);
display.setTextSize(2);
display.println("Hello, Juno!");
```

The display interface also provides `height()`, `drawPixel(...)`, `print(...)`, and `println(...)`. Applications can
receive a mock `Display` in desktop unit tests.

### QR codes and Wi-Fi provisioning

`QrCode` (package `io.github.jabrena.juno.util.qr`) encodes a QR code on the board and draws it on any `Display`. It
handles text, URLs, and the `WIFI:` payload that phone cameras offer to join, using versions 1 to 10 (up to 271 bytes)
at one of the four `QrErrorCorrection` levels. Create the encoder once at startup: encoding and drawing allocate
nothing.

```java
QrCode qr = new QrCode();
qr.encodeWifi("Juno-Setup", "passphrase", QrErrorCorrection.MEDIUM);
qr.draw(display, 0, 0, qr.scaleToFit(display.height()));
qr.encodeText("http://192.168.4.1/", QrErrorCorrection.MEDIUM);
```

[`CardputerWifiQrProvisioning`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/display/qr/CardputerWifiQrProvisioning.java)
uses a QR code to provision Wi-Fi. `WifiProvisioner.openAccessPoint(...)` scans for nearby networks, then opens a setup
access point with a random passphrase. The display shows that access point as a QR code, plus the address of the setup
page. Scanning the code joins the phone to the access point. The page, `wifi-setup.html`, is served from flash and
lists the scanned networks; a hidden network can be typed in instead. Pick a network and type its password.
`WifiProvisioner.serve(...)` then joins it, stores `wifi.ssid` and `wifi.password` in the secret store, and the display
shows `Connected to <ssid>`. If the join fails, the setup network comes back and the form can be sent again.

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.display.qr.CardputerWifiQrProvisioning \
  -Djuno.board=m5stack-cardputer
```

### Keyboard

`MCU.getKeyboard()` returns the Cardputer's built-in keyboard. Initialize it once, call `update()` in the main loop,
and inspect the state after `isChanged()` reports a transition.

```java
Keyboard keyboard = MCU.getKeyboard();
keyboard.begin();
while (true) {
    keyboard.update();
    if (keyboard.isChanged() && keyboard.isPressed()) {
        for (int index = 0; index < keyboard.keyCount(); index++) {
            Serial.println(keyboard.keyAt(index));
        }
    }
    Delay.millis(20);
}
```

`keyAt(...)` returns printable character codes or `Keyboard.BACKSPACE`, `Keyboard.TAB`, and `Keyboard.ENTER`.
`isKeyPressed(...)` checks one character or control key. Shift, Control, Alt, Fn, and Option have dedicated state
methods, so no array or collection needs to be allocated while polling.

### Speaker

`MCU.getAudio()` returns the built-in speaker. `tone(frequencyHz, durationMillis)` plays a note,
`setVolume(...)` sets the loudness and `stop()` silences it. The API is available on the Cardputer; a dedicated
Cardputer audio example has not yet been added.

```java
Audio audio = MCU.getAudio();
audio.setVolume(128);
audio.tone(440, 500);
```

### Battery

`MCU.getBattery()` reports the built-in battery's estimated charge level in percent and its voltage in
millivolts.

```java
Battery battery = MCU.getBattery();
Serial.print(battery.levelPercent());
Serial.println("%");
```

### USB HID mouse

The Cardputer's ESP32-S3 can act as a USB HID mouse through its core's TinyUSB stack. Call `begin()` once,
then `move(x, y)` moves the computer's pointer by that many pixels:

```java
Mouse mouse = MCU.getMouse();
mouse.begin();

while (true) {
    mouse.move(50, 0);   // right
    Delay.millis(1000);
    mouse.move(0, 50);   // down
    Delay.millis(1000);
    mouse.move(-50, 0);  // left
    Delay.millis(1000);
    mouse.move(0, -50);  // up
    Delay.millis(1000);
}
```

Once uploaded, the program keeps moving the pointer of the computer it is plugged into; disconnect the board or upload
another program to stop it.

[`RatonLoco`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/RatonLoco.java) moves the host pointer around a square on every board with a USB HID mouse. The native TinyUSB device may receive a new serial-port path after flashing: use `arduino-cli board list` and pass
that new `/dev/cu.usbmodem...` path as `-Djuno.port` if the monitor does not attach.

### Bluetooth keyboard: a slide changer

`MCU.getBluetoothKeyboard()` makes the Cardputer a Bluetooth LE HID keyboard. The laptop pairs with it like any wireless
keyboard; after that, `write` sends one keystroke. A key is a printable ASCII character, typed on the US layout, or one
of the `BluetoothKeyboard` constants (`LEFT_ARROW`, `RIGHT_ARROW`, `PAGE_DOWN`, `F5`, the modifiers...):

```java
BluetoothKeyboard clicker = MCU.getBluetoothKeyboard();
clicker.begin("Juno Clicker");
while (true) {
    if (clicker.isConnected()) {
        clicker.write(BluetoothKeyboard.RIGHT_ARROW);   // next slide
    }
    Delay.millis(5000);
}
```

[`CardputerSlideClicker`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/hid/CardputerSlideClicker.java)
turns the Cardputer into a presentation clicker. It listens to the four keys printed with arrows: `;` sends Up Arrow,
`,` Left Arrow, `.` Down Arrow and `/` Right Arrow, so the slides move in either direction. Every other key does
nothing. The screen shows `Pairing...` until a laptop connects and `Paired` after it does. Below the status, the four
arrows show which one was sent last. Flash it with:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.hid.CardputerSlideClicker \
  -Djuno.board=m5stack-cardputer -Djuno.port=<PORT>
```

Pair **Juno Clicker** once from the laptop's Bluetooth settings. After a disconnect the Cardputer advertises again, so
the laptop reconnects on its own. To unpair, hold **Fn** and press **esc** (the top-left key): the Cardputer drops the laptop,
forgets the pairing and shows `Pairing...` again; remove **Juno Clicker** on the laptop as well before pairing it
again. On a Mac the first pairing opens the
Keyboard Setup Assistant, because macOS does not know the keyboard's layout; quit it, as a clicker only sends arrow
keys.

## Build and run

Run `juno:install-deps` once to install the M5Stack ESP32 board package and the official M5Cardputer library along with
the other supported board cores and libraries. Then compile and upload an example, for instance the battery report:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.battery.M5CardputerBatteryLevel \
  -Djuno.board=m5stack-cardputer
```

Open the serial monitor in another terminal:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor \
  -Djuno.board=m5stack-cardputer
```

The monitor uses 115200 baud by default, matching `Serial.begin(BaudRate.BAUD_115200)`.
