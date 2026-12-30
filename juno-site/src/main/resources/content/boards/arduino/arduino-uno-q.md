---
title: "Arduino UNO Q"
description: "Board notes for the Arduino UNO Q (STM32U585, Zephyr core) and what Juno supports on it."
layout: page
---

The UNO Q combines two processors on one UNO-form-factor board. A Qualcomm Dragonwing QRB2210 runs Debian Linux, and an
STM32U585 runs Arduino sketches under Zephyr for real-time I/O. Juno compiles for the STM32 with its Thumb-2 backend; it
does not run programs on the Linux processor. The `MCU` facade is the entry point for the board's peripherals.

Support for this board is being brought back in stages. The language, threads, local hardware, TCP and UDP
sockets, the HTTP and HTTPS servers and clients, and Bluetooth LE work today. The radios belong to the Linux side, and
Juno reaches them through Arduino's router. Email is not back yet.
[Issue #703](https://github.com/jabrena/juno/issues/703) tracks the remaining work.

<img src="../../../images/boards/arduino-uno-q.png" alt="Arduino UNO Q" width="280">

## Core specification

| Characteristic | Linux side | Real-time side used by Juno |
|---|---|---|
| Processor | Qualcomm Dragonwing QRB2210 | STMicroelectronics STM32U585AIGT6 |
| CPU architecture | Quad-core Arm Cortex-A53 | 32-bit Arm Cortex-M33 with floating-point unit |
| Maximum CPU clock | 2.0 GHz | 160 MHz |
| Operating system | Debian Linux | Zephyr RTOS |
| Memory | 2 GB or 4 GB LPDDR4 | 786 kB SRAM, 256 kB of it for the sketch |
| Non-volatile storage | 16 GB or 32 GB eMMC | 2 MB flash, 768 kB of it for the sketch |
| Wireless | Dual-band Wi-Fi 5 and Bluetooth 5.1 | None of its own |
| Arduino CLI FQBN | Not applicable | `arduino:zephyr:unoq:link_mode=static` |
| Juno board id | Not applicable | `arduino-uno-q` |

## What Juno supports

| Feature | Status | Notes | Checked on |
|---|:---:|---|---|
| `Gpio`, `DigitalOutput`, `Delay`, `Clock`, `Serial` | ✓ | `D0`–`D13` and `A0`–`A5` through `MCU.getGpio()`. | The board |
| Virtual threads, `synchronized` | ✓ | One carrier with 1 ms time slices; a loop that never yields is still preempted. See [`VirtualThreads`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/language/VirtualThreads.java). | The board |
| Double-precision `java.lang.Math` | ✓ | | The board |
| `UUID.randomUUID()` | ✓ | Zephyr's cryptographic random service. | The board |
| `BoardMemory` flash and arena figures | ✓ | | The board |
| Onboard LED matrix | ✓ | 13 × 8 through `MCU.getDisplay()`, a monochrome `Display`; the UNO R4 WiFi's is 12 × 8. | The board |
| Locks, `StructuredTaskScope`, `ScopedValue` | ✓ | | The build |
| `BigInteger`, `BigDecimal`, `MathContext`, JSON | ✓ | | The build |
| `SdCard` | ✓ | On a shield's microSD slot. | The board |
| TFT Touch Shield | ✓ | Draws through Zephyr's raw GPIO port API; touch works too. | The board |
| TCP sockets | ✓ | `java.net.Socket`, through the Linux side. See [`QSocketEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/QSocketEcho.java). | The board |
| HTTP server | ✓ | One connection at a time, through the Linux side. See [`HttpServerStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/HttpServerStatus.java). | The board |
| HTTPS server | ✓ | One connection at a time. The TLS session runs on the microcontroller, with BearSSL. See [`QHttpsServer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/QHttpsServer.java). | The board |
| HTTP client | ✓ | `java.net.http`, through the Linux side. See [`JdkHttpRequests`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpRequests.java). | The board |
| HTTPS client | ✓ | Linux does the TLS and checks the certificate. See [`JdkHttpsCertificates`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpsCertificates.java). | The board |
| UDP, internet time | ✓ | `java.net.DatagramSocket` and `LocalDateTime.now()`, through the Linux side. See [`QSocketDatagramEcho`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/socket/QSocketDatagramEcho.java). | The board |
| Email | — | Planned, through the Linux side. | |
| Bluetooth LE joysticks and other input devices | ✓ | `MCU.getBluetoothHidHost()` pairs with the device and reads its reports. Tried with the VR-PARK joystick. See [`VrParkJoystickTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/joystick/VrParkJoystickTFT.java). | The board |
| Bluetooth LE scan and connections | ✓ | `MCU.getBluetoothLe()`, with the `ArduinoBLE` library. Advertising is not available. | The build |
| `SecretStore` | — | The board has no store Juno can use. | |
| USB HID mouse | — | The Zephyr core has no `HID.h`. | |
| `@Watchdog` | — | The Zephyr firmware does not enable its watchdog subsystem. | |
| [LLVM backend](#asm-and-llvm-speed) | ✓ | Optional; the assembly backend is the default. | The board |

"The build" means the program compiles and links with the real Arduino core but has not been run on the board. A program
that uses a feature marked — fails to compile, with a message that names the board and the missing capability.

## Memory

The sketch gets 256 kB of RAM. The arena is 64 KB by default, and `juno.Xmx` can raise it to 226928 bytes.

Juno links the sketch statically, so its code runs from flash. The Zephyr core's own default, dynamic linking, copies the
code into the same 256 kB of RAM. Static linking leaves more of it for your program: `VirtualThreads` needs 23 kB of RAM
with an 8 KB arena, against 55 kB when linked dynamically.

## Draw on the LED matrix

`MCU.getDisplay()` returns the matrix as a `Display`: draw into it, then `flush` sends the frame to the LEDs.

```java
Display display = MCU.getDisplay();

for (int column = 0; column < display.width(); column++) {
    display.fillScreen(Display.BLACK);
    display.fillRect(column, 0, 1, display.height(), Display.WHITE);
    display.flush();
    Delay.millis(100);
}
```

## Network

Linux joins the Wi-Fi network and keeps its password, so a Juno program needs neither. Join once, from a computer with the
board on USB, using the `adb` that the Zephyr core installs:

```bash
adb shell "nmcli device wifi connect '<WIFI_SSID>' password '<PASSWORD>'"
adb shell 'ip -4 -br addr show wlan0'   # the board's address
```

- `MCU.getWifi().begin("", "")` starts the bridge to Linux; its arguments are not used. `status()` then reports a
  connection as soon as the bridge runs: the router does not say whether Linux is online, so opening a socket is the
  real check, as [`QWifiStatus`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/wifi/QWifiStatus.java) does.
- `localIP`, `gatewayIP` and `macAddress` return zeros, and a scan fails, because only Linux knows them.
- An answer from the HTTP server takes about 50 ms on an open connection. Every exchange crosses a 115200 baud serial
  link inside the board, so large bodies are slow.
- For HTTPS, Linux does the handshake and checks the certificate chain, host name and dates against its own root
  certificates. A program can [trust its own certificate](../../apis/internet/httpclient#trusting-your-own-certificate)
  instead. SPKI pins are refused, because Linux does not show Juno the server's key.
- A request waits at most 15 seconds for its connection, even when its timeout is longer. Bodies arrive at about 7 KB
  per second.
- The router does one thing at a time for the board since version 0.7.0. While Linux tries to reach a host that does not
  answer, up to about two minutes, every other request and `Serial` wait too, even after the request itself has timed
  out. A host that refuses the connection answers at once.
- To see new clients without that wait, the HTTP server connects to its own port several times a second. A new
  connection is answered in about 180 ms.
- The HTTPS server keeps its private key on the microcontroller: Linux only carries encrypted bytes. It speaks TLS 1.2,
  with an EC or RSA key. A new connection is answered in about 400 to 600 ms, the next requests on it in about 40 ms.
  A client that connects and says nothing holds the others up for three seconds.
- `HttpsServer` takes about 46 kB more RAM than the plain server, besides the arena. The Maven plugin brings BearSSL with it, so there is no
  library to install, but the first build of such a program compiles all of it and takes a minute or more longer.
- Linux delivers a broadcast to the board's own socket too, so a program that answers broadcasts must not send its own to
  the port it listens on.
- If a program restarts, Juno closes the listener and the UDP sockets that the one before left in Linux.
- A thread of its own carries a `DatagramSocket`'s datagrams to and from Linux, so `send` and `receive` do not hold the
  program while the bridge works. `send` returns before the datagram has left, and does not report that it was lost.
  Up to four datagrams of 512 bytes wait on the board each way; longer ones work, but hold the program. The thread takes
  about 8 KB of RAM, only in a program that opens a `DatagramSocket`.

To try a socket, set `PEER` in `QSocketEcho` to your computer's address and start this echo server on the computer before
you upload. It serves one connection:

```bash
python3 -c 'import socket
s=socket.create_server(("",7007)); c,_=s.accept()
while d:=c.recv(64): c.sendall(d)'
```

The program prints `tcp exchange match=1` every five seconds. If it stays at `connecting to the echo server`, the
computer's firewall is dropping the connection or the address is wrong.

## Bluetooth LE

A Juno program takes the Bluetooth radio over from Linux while it uses it, so Linux has no Bluetooth meanwhile. Nothing
needs setting up on the Linux side.

`MCU.getBluetoothHidHost()` pairs with an input device by the name it advertises, as a phone would, and reads its
reports. `VrParkJoystick` turns those of the VR-PARK joystick into directions and buttons:

```java
VrParkJoystick joystick = new VrParkJoystick(MCU.getBluetoothHidHost());
joystick.setOrientation(VrParkJoystick.Orientation.VERTICAL);
if (joystick.connect(15_000)) {
    while (joystick.isConnected()) {
        if (joystick.poll()) {
            Serial.println(joystick.y());
            Serial.println(joystick.pressed());
        }
    }
}
```

- `HORIZONTAL`, the default, is the joystick held sideways with the stick on the right; `VERTICAL` is upright with the
  stick on top. `x()` and `y()` follow the way it is held: left and up are negative.
- [`VrParkJoystickTFT`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/device/joystick/VrParkJoystickTFT.java) shows the joystick on the TFT Touch Shield. A touch turns the view, and
  its Connect and Disconnect buttons let another board take over the joystick.
- The [CoreP4X page](../../boards/esp32/m5stack-core-p4x#a-bluetooth-le-joystick) explains the joystick's modes and what
  its buttons send.
- The program pairs again on each connection and stores no keys.
- Use either `getBluetoothHidHost()` or `getBluetoothLe()` in a program: there is only one radio.
- Every packet from the radio takes about 10 ms to cross from Linux. A scan therefore reports a device once, with the
  signal strength it had at that moment.

## ASM and LLVM speed

Measured on the board with Juno's own benchmarks, each built with the assembly backend and with LLVM. A smaller time is
better; each is the best of several runs. LLVM gains much less here than on the ESP32 boards, and some code is slower.

| Benchmark | ASM | LLVM | LLVM is |
|---|---:|---:|---:|
| 12 queens, `int` recursion | 1,852 ms | 1,688 ms | 1.10× faster |
| Sieve of Eratosthenes to 10,000 | 64.8 ms | 74.3 ms | 1.15× slower |
| Interface call | 2,069 ns | 1,852 ns | 1.12× faster |
| Virtual call | 1,600 ns | 1,762 ns | 1.10× slower |
| Lambda call | 2,091 ns | 1,904 ns | 1.10× faster |
| `instanceof` | 1,816 ns | 1,879 ns | 1.03× slower |
| Two-dimensional array access | 1,987 ns | 1,861 ns | 1.07× faster |
| Throw and catch | 4,997 ns | 4,909 ns | about the same |

The nanosecond rows are the time per pass of the benchmark's loop, which does a little more than the operation it is
named after.

| Program | Flash, ASM | Flash, LLVM | Static RAM, both |
|---|---:|---:|---:|
| `IntBenchmark` | 29,236 bytes | 28,752 bytes | 73,572 bytes |
| `ObjectModelBenchmark` | 33,284 bytes | 31,040 bytes | 73,568 bytes |

The static RAM includes the default 64 KB arena. For the LLVM backend, add
`-Djuno.backend=llvm -Djuno.llvm.home=<arm-clang>` to the commands below. It needs an
[ARM clang](../../../features/juno-maven-plugin#installing-an-arm-clang).

## Build and run

Install the Zephyr core and the `Arduino_RouterBridge` library once. Every UNO Q program needs both, even one that uses
no network. Juno is checked with version 1.1.0 of the core:

```bash
arduino-cli core install arduino:zephyr@1.1.0
arduino-cli lib install Arduino_RouterBridge Arduino_RPClite
```

`Arduino_RPClite`, which the bridge uses, must be 0.4.0 or later. An older one stops for good, with `Serial`, if Linux
answers a request that the program before had made.

A program that uses the network also needs version 0.8.0 or later of the router on the Linux side; Juno is checked with
0.11.0. Older versions have no UDP, and a long certificate error stops them. Update the board's Arduino packages, which also
removes unused App Lab containers and images, and check the version:

```bash
adb shell -t 'arduino-app-cli system update --only-arduino --yes'
adb shell 'dpkg -l arduino-router'
```

Then compile and upload an example:

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.language.VirtualThreads \
  -Djuno.board=arduino-uno-q -Djuno.port=<PORT>
```

`VirtualThreads` prints its result once, as soon as it starts, so open the monitor in another terminal **before** you
upload. The upload does not use the serial port, so the monitor can stay open:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-q -Djuno.port=<PORT>
```

The Linux side keeps serial output that nobody has read. If the monitor starts with lines from the previous program, wait
for them to finish or restart the monitor.
