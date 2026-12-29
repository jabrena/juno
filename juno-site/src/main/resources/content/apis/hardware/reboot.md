---
title: "Reboot"
description: "MCU.reboot: restarting the board from a Juno program, after a delay."
layout: page
---

`MCU.reboot(millis)` restarts the board, as its reset button does. The program starts again from `main`, and only what
it stored, for example in the [secret store](../../secrets) or on the [SD card](../../sdcard), is kept. It works on
every board:

```java
MCU.reboot(1500);   // restart in a second and a half
```

The other threads keep running during the delay. An HTTP handler can therefore answer its request and then restart: the
delay gives the answer time to reach the browser. The call does not return.

It restarts the microcontroller only. A radio with a processor of its own, such as the UNO R4 WiFi's, can keep the state
it had. On the boards with [over-the-air updates](../../ota), `Ota.restart()` is the same restart without a delay.

To recover from a program that hangs, use the `@Watchdog` annotation instead: it restarts the board without the
program's help.

## Examples

- [`Reboot`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/Reboot.java) counts to five and
  restarts, on any board.
- [`WifiManager`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/WifiManager.java)
  forgets the saved Wi-Fi network from a web page and restarts, so the board can be
  [set up again](../../internet/wifi#setting-up-wi-fi-from-a-phone).
