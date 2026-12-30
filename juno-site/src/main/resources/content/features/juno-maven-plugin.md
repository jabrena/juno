---
title: "Maven Plugin"
description: "The juno-maven-plugin goals: compile, verify, flash and monitor."
layout: page
---
{|
[`juno-maven-plugin`](https://github.com/jabrena/juno/tree/main/juno-maven-plugin) is the Maven integration for Juno. It turns compiling
a Java entry point into a sketch, verifying it with `arduino-cli`, uploading it, and opening the
serial monitor into ordinary Maven goals, so a full edit/flash/observe cycle needs no hand-written
`arduino-cli` invocations. See [Getting Started](../../getting-started) for installing `arduino-cli` itself.

## Goals

| Goal | Default phase | What it does |
|---|---|---|
| `juno:install-deps` | (none — run explicitly) | Installs the supported Arduino cores (including M5Stack ESP32) and every optional library any current example needs, once per machine. |
| `juno:compile` | `process-classes` | Runs Juno's compiler for `<mainClass>` and writes the generated `.S` assembly, `Shim.cpp` runtime, and `.ino` wrapper. |
| `juno:verify` | `verify` | Runs `juno:compile`, then compiles the generated sketch with `arduino-cli compile` — no board required. |
| `juno:flash` | (none — run explicitly) | Runs `juno:compile` and `juno:verify`, resolves the board's serial port, and flashes it with `arduino-cli upload`. |
| `juno:boards` | (none — run explicitly) | Lists the connected boards and serial ports (address, protocol, board name, FQBN). Read-only. |
| `juno:monitor` | (none — run explicitly) | Resolves the board's serial port and opens an interactive `arduino-cli monitor` session; with `-Djuno.syslog=<port>`, receives the board's syslog messages over the network instead. |

`compile`, `verify`, and `flash` each (re)build the sketch first, so running any one of them
always reflects the current Java source — there is no separate "just compile" step to remember.

## Configuration

Add the plugin to a module's `pom.xml`. There is no default program: name the one to compile on each
invocation with `-Djuno.main=...`, or, in a module with a single program, fix it with `<mainClass>`:

```xml
<plugin>
    <groupId>io.github.jabrena</groupId>
    <artifactId>juno-maven-plugin</artifactId>
    <version>${project.version}</version>
</plugin>
```

Board programs cannot read build-machine environment variables: `System.getenv(...)` is rejected by the compiler so a
credential cannot be embedded in firmware. Provision board credentials with `juno:secret` and read them through
`SecretStore` instead.

This is how [`juno-examples/pom.xml`](https://github.com/jabrena/juno/blob/main/juno-examples/pom.xml) is set up: it holds
many programs, so every `compile`, `verify` or `flash` names one, for example
`-Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink`. Without it the goal fails and says how to pass it.

| Property | Goals | Default | Purpose |
|---|---|---|---|
| `juno.main` | `compile`, `verify`, `flash` | *(required)* | Fully qualified entry-point class. |
| `juno.outputDirectory` | `compile`, `verify`, `flash` | `${project.build.directory}/juno` | Where generated sketch directories are written.
| `juno.gcLog` | `compile`, `verify`, `flash` | `false` | Emit one `Serial` line per garbage collection (see [docs/FEATURES.md](../)). |
| `juno.board` | `compile`, `verify`, `flash`, `monitor` | *(required without a single-board `@Board` declaration)* | Which board to build for (`arduino-uno-r4-wifi`, `arduino-uno-r3`, `arduino-nano-esp32`, `m5stack-cardputer`, `m5stack-core-p4x`, `lilygo-t-display-s3`, …). |
| `juno.arduinoCli` | `verify`, `flash`, `boards`, `monitor`, `install-deps` | `arduino-cli` | Executable name or path. |
| `juno.fqbn` | `compile`, `verify`, `flash`, `monitor` | derived from `@Board` | Overrides the target FQBN. |
| `juno.port` | `flash`, `monitor` | auto-detected | Serial port, when more than one matching board is connected. |
| `juno.dfuSerial` | `flash`, `secret` | *(unset)* | USB serial number of the board to upload to, for boards that upload with `dfu-util` (Portenta H7, Nano ESP32). `dfu-util` stops when more than one DFU device is connected (a Nano ESP32 offers DFU whenever it is plugged in); this narrows it to one. `system_profiler SPUSBDataType` (macOS) or `lsusb -v` (Linux) shows the serial. |
| `juno.baudRate` | `monitor` | `115200` | Must match the program's `Serial.begin(...)` rate (see [docs/SERIAL.md](../../apis/observability/serial)). |
| `juno.monitorDtr` / `juno.monitorRts` | `monitor` | on; off on the AI Thinker ESP32-CAM | Whether the monitor asserts the port's DTR / RTS lines. The ESP32-CAM's USB-serial adapter wires them to EN and GPIO0, so asserted lines hold it in reset or download mode; set `true` to override. |
| `juno.backend` | `compile`, `verify`, `flash` | `asm` | `llvm` builds with the experimental [LLVM backend](#experimental-llvm-backend) instead of Juno's own assembly backend. |
| `juno.llvm.home` | `compile`, `verify`, `flash` | *(required with `juno.backend=llvm`)* | The directory whose `bin/clang` is LLVM 22.1.4 with the board's target: Espressif's clang for the ESP32 boards (see [Installing esp-clang](#installing-esp-clang)), upstream LLVM for the UNO R3, UNO R4 WiFi, UNO Q and Portenta H7 (see [Installing an ARM clang](#installing-an-arm-clang)). |
| `juno.syslog` | `monitor` | *(unset: serial)* | UDP port to receive RFC 5424 syslog on, e.g. `5514`; no board or serial port is needed (see [Remote logging with syslog](../../apis/internet/wifi#remote-logging-with-syslog)). |

Every property can be set in `<configuration>` or passed with `-D` on the command line; `-D`
always wins for a given run.

## Typical workflow

Run these four commands in order. The examples use the `Blink` program and the UNO R4 WiFi; for another board, change
`-Djuno.board` and `-Djuno.main`.

Before the first run, install the cores and libraries once per machine with `./mvnw -f juno-examples/pom.xml juno:install-deps`
(it installs the supported Arduino cores, including M5Stack ESP32, and every optional library an example needs).

### 1. List the boards

```bash
./mvnw -f juno-examples/pom.xml juno:boards
```

Lists the connected boards and serial ports (address, protocol, board name, FQBN). It is read-only and changes nothing.
Use it to confirm the board is detected and to find the `<PORT>` for `-Djuno.port`.

The board ids you pass as `-Djuno.board` are:

| Board | `-Djuno.board` |
|---|---|
| Arduino UNO R3 | `arduino-uno-r3` |
| Arduino UNO R4 WiFi | `arduino-uno-r4-wifi` |
| Arduino UNO Q | `arduino-uno-q` |
| Arduino Nano ESP32 | `arduino-nano-esp32` |
| AI Thinker ESP32-CAM | `ai-thinker-esp32-cam` |
| M5Stack Cardputer | `m5stack-cardputer` |
| M5Stack CoreP4X | `m5stack-core-p4x` |
| LILYGO T-Display-S3 | `lilygo-t-display-s3` |
| Raspberry Pi Pico 2 W | `raspberry-pi-pico-2-w` |

### 2. Compile and check with arduino-cli (no board needed)

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-uno-r4-wifi
```

Generates the sketch and compiles it with `arduino-cli`. It does not touch hardware.

### 3. Flash the board

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-uno-r4-wifi
```

Flashes the sketch. `flash` auto-detects the port when exactly one matching board is connected; otherwise pass
`-Djuno.port=<PORT>` with the port from step 2.

### 4. Watch the Serial output

```bash
./mvnw -f juno-examples/pom.xml juno:monitor \
  -Djuno.board=arduino-uno-r4-wifi
```

Opens the serial monitor at 115200 baud (`-Djuno.baudRate` to change it). Always use `juno:monitor` rather than a raw
`arduino-cli monitor` call: it resolves the same port logic as `flash` and defaults to the baud rate every
`juno-examples` program uses.

### Watch a board over the network

A program that logs with [`Syslog`](../../apis/internet/wifi#remote-logging-with-syslog) can be followed without a USB cable, for
example a robot driving across the floor:

```bash
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.syslog=5514
```

The goal listens on UDP port 5514 on every interface, so broadcast messages arrive too, and prints one line per message
with its arrival time, severity, host and app name until Ctrl+C. It needs no `-Djuno.board` and opens no serial port.
The computer's firewall must allow incoming UDP on that port; on macOS, allow Java when asked.

## Juno flags

Four `juno.*` properties change the runtime that the program is built with. They work like the JVM's `-Xmx`, `-Xss`
and thread options: they change what the program can hold, never what it means. Set them in `<configuration>` or pass
them with `-D`:

| Flag | Default | What it sets |
|---|---|---|
| `juno.Xmx` | 8 KB on most boards; 1 KB on the UNO R3 | The size of the garbage-collected arena, where every `new`, array, string and object lives. Each board has a maximum; see the [Memory Model](../memory-model#board-memory-profiles). |
| `juno.Xss` | 512 bytes on the AVR boards; 2048 on the UNO R4 WiFi; 4096 on the Pico 2 W and the UNO Q; 8192 on the ESP32 boards and the Portenta H7 | The stack of each carrier (on AVR, of each extra task). Each board has a maximum. |
| `juno.carriers` | 2 on the ESP32 boards, the Pico 2 W and the Portenta H7; 1 elsewhere | How many carriers run threads: `1` or `2`, at most the board's carriers. Use `1` only in test environments that cannot run both cores. On the Portenta H7, two carriers build and flash a second image, for the Cortex-M4. |
| `juno.gcLog` | `false` | When `true`, the garbage collector prints one `Serial` line per collection with the arena bytes used before and after. |

Sizes take the JVM's syntax: bytes, or a number followed by `k`, `m` or `g`. The arena size must be at least 512 bytes
and a multiple of 8, and the task stack size must be at least 512 bytes and a multiple of 8. Each board also has
a maximum for both sizes; a larger value fails the build and names the maximum.

```bash
./mvnw compile juno:flash -Djuno.Xmx=11k -Djuno.gcLog=true
./mvnw compile juno:flash -Djuno.Xss=1536
```

Increase `juno.Xmx` when the program keeps large data sets in RAM. The compiler's startup estimate suggests a size
when the default is too small (`JUNO-RISK-002`). Use `juno.gcLog` with `juno:monitor` to see how full the arena gets.
The values that the examples need are noted in their Javadoc.

`juno.Xmx` never sizes external memory. On the Nano ESP32, AI Thinker ESP32-CAM and Portenta H7, caller-owned bulk bytes can use the static
`ExternalMemory` API, which reports negative results instead of triggering the Java garbage collector. Release each positive handle
exactly once; the collector only manages ordinary Java objects and arrays in the internal arena. Camera users should call
`Camera.begin()` before networking or capture; the ESP32-CAM driver owns its PSRAM frame buffers and copies frames into a
caller-owned Java array.

## Experimental LLVM backend

With `-Djuno.backend=llvm`, Juno writes LLVM IR instead of assembly and has `clang -O2` turn it into the board's code.
It covers the ESP32 boards (Arduino Nano ESP32, AI Thinker ESP32-CAM, M5Stack Cardputer, LILYGO T-Display-S3 and the RISC-V M5Stack CoreP4X), the
Arduino UNO R3, the Arduino UNO R4 WiFi, the Arduino UNO Q and the Arduino Portenta H7. CPU-bound code runs about 1.4 to 2.3 times as fast
as with the assembly backend on the Xtensa ESP32 boards, and up to 3 times as fast on the [CoreP4X](../../boards/esp32/m5stack-core-p4x#asm-and-llvm-speed).

On the Portenta H7, threads run on both cores by default (`juno.carriers=2`). The Cortex-M4 runs the same code as the
Cortex-M7 but has no double-precision FPU, so with two carriers the backend generates code for the Cortex-M4, and
`double` arithmetic goes through software routines on both cores. With `-Djuno.carriers=1`, or in a program without
threads, it generates code for the Cortex-M7 and its double-precision FPU.

```bash
./mvnw -f juno-examples/pom.xml compile juno:flash -Djuno.main=io.github.jabrena.juno.language.IntBenchmark \
  -Djuno.board=arduino-nano-esp32 -Djuno.backend=llvm -Djuno.llvm.home=$HOME/esp-clang-22.1.4
```

### Installing esp-clang

The backend needs Espressif's fork of LLVM, which has the Xtensa target that upstream LLVM lacks. The plugin does not
install it: download it once per machine. Use the release that CI uses, `esp-22.1.4_20260825`:

1. From the [release page](https://github.com/espressif/llvm-project/releases/tag/esp-22.1.4_20260825), download the
   `clang-esp-22.1.4_20260825-<platform>.tar.xz` archive for your machine: `aarch64-apple-darwin` (Apple silicon Mac),
   `x86_64-apple-darwin` (Intel Mac), `x86_64-linux-gnu` or `aarch64-linux-gnu`. It is about 350 MB.
2. Check it against the SHA-256 listed in the release's `clang-esp-22.1.4_20260825-checksum.sha256`:

   ```bash
   shasum -a 256 clang-esp-22.1.4_20260825-aarch64-apple-darwin.tar.xz
   ```

3. Extract only `clang`. The whole archive takes 2.4 GB, but Juno only runs `clang` on its IR, which needs no headers or
   libraries, so 104 MB is enough:

   ```bash
   mkdir -p ~/esp-clang-22.1.4
   tar -xJf clang-esp-22.1.4_20260825-aarch64-apple-darwin.tar.xz -C ~/esp-clang-22.1.4 \
     --strip-components=1 esp-clang/bin/clang-22 esp-clang/bin/clang
   ~/esp-clang-22.1.4/bin/clang --print-targets | grep xtensa
   ```

   If `clang` reports a missing shared library (a Linux build may link one from the archive's `lib/`), extract
   `esp-clang/lib` as well.

4. Delete the archive, and pass `-Djuno.llvm.home=$HOME/esp-clang-22.1.4` to `juno:compile`, `juno:verify` and
   `juno:flash`.

### Installing an ARM clang

The UNO R4 WiFi, the UNO Q and the Portenta H7 need a clang with the ARM target. esp-clang has only Xtensa, so use upstream LLVM,
the same 22.1.4 release (it also has the AVR target the UNO R3 needs):

1. From the [release page](https://github.com/llvm/llvm-project/releases/tag/llvmorg-22.1.4), download
   `LLVM-22.1.4-<platform>.tar.xz` for your machine, e.g. `LLVM-22.1.4-macOS-ARM64.tar.xz` (Apple silicon Mac) or
   `LLVM-22.1.4-Linux-X64.tar.xz`. It is about 1.5 GB.
2. Check it against the SHA-256 the release page lists for it:

   ```bash
   shasum -a 256 LLVM-22.1.4-macOS-ARM64.tar.xz
   ```

3. Extract only `clang`, which needs about 240 MB:

   ```bash
   tar -xJf LLVM-22.1.4-macOS-ARM64.tar.xz LLVM-22.1.4-macOS-ARM64/bin/clang LLVM-22.1.4-macOS-ARM64/bin/clang-22
   mv LLVM-22.1.4-macOS-ARM64 ~/llvm-22.1.4
   ~/llvm-22.1.4/bin/clang --print-targets | grep -w arm
   ```

4. Delete the archive, and pass `-Djuno.llvm.home=$HOME/llvm-22.1.4`. The backend adds each core's floating-point
   ABI itself: `-mfloat-abi=hard -mfpu=fpv4-sp-d16` for the UNO R4's Renesas core, `-mfloat-abi=hard
   -mfpu=fpv5-sp-d16` for the UNO Q's Zephyr core, `-mfloat-abi=softfp` with
   `-mfpu=fpv5-d16` (or `fpv4-sp-d16` on two carriers) for the Portenta H7's Mbed core.

## Runtime-risk inspection

Every `compile` (standalone CLI or `juno-maven-plugin`'s `compile`/`verify`/`flash` goals)
analyzes the optimized, closed-world IR and prints the findings automatically, before running or
uploading the program. The resulting `CompilationReport.runtimeRisks()` data is also available
programmatically as immutable records with stable diagnostic codes.

The first analysis slice reports:

| Code | Meaning |
|------|---------|
| `JUNO-RISK-001` | Arena allocation occurs directly or transitively inside a control-flow loop, including a runtime `String` built with `+`, `String.valueOf`, `StringBuilder.toString()` or `JsonValue.asString()`. |
| `JUNO-RISK-002` | The conservative startup allocation estimate exceeds the fixed arena capacity. |
| `JUNO-RISK-003` | A recursive call cycle makes generated call depth and stack usage unbounded. |
| `JUNO-RISK-004` | Array accesses exist for which Juno cannot emit a bounds check. |
| `JUNO-RISK-005` | Integer/long division or remainder (including `Math.floorDiv`/`floorMod`) may receive a zero divisor and panic. |
| `JUNO-RISK-006` | A dereference uses a value proven null at compile time. |
| `JUNO-RISK-007` | A `StringBuilder` is created with a capacity that is not a compile-time constant; the arena must hold that many bytes, or the program stops. |
| `JUNO-RISK-008` | `Thread.startVirtualThread` or `StructuredTaskScope.fork` sits in a control-flow loop; only three threads can be active beside the caller. |
| `JUNO-RISK-009` | More than three virtual threads or subtasks are started with no `join` in between. |
| `JUNO-RISK-010` | A thread body (found where a lambda or object is passed to `startVirtualThread`/`fork` in the same method) starts a thread or opens a task scope, competing for the same four slots. |
| `JUNO-RISK-011` | A thread body reaches a recursive cycle, or its estimated stack exceeds the smallest thread stack (2 KiB on the UNO R4 WiFi). |
| `JUNO-RISK-012` | (info) A `static final` constant-initialized array stays in the arena instead of flash, because a read passes it on, stores it, writes it or selects it across a branch. |

The arena capacity and the count of bounds-checked array accesses (checked at run time, or proved safe
at compile time) are exact compiler facts. Arena,
static-RAM, and stack figures are conservative source-level estimates: alignment is overestimated,
branch feasibility is not modeled, and the downstream C++ compiler may optimize stack locals. The
Arduino linker's final memory report is authoritative. Risk findings warn; they do not currently
reject compilation.

Two board examples make the distinction observable:

- `RuntimeRiskSafePulse` allocates once, has generated bounds checks, and should report no findings;
  it blinks alternating 120/360 ms pulses indefinitely.
- `RuntimeRiskArenaExhaustion` is intentionally unsafe. It allocates 1 KiB on every loop iteration; its
  `JUNO-RISK-001` warning predicts a pre-collection worst case before upload. With the conservative
  garbage collector, whether it actually exhausts the arena now depends on reachability: if each
  iteration's block is dropped before the next (nothing on the stack still points to it), the collector
  reclaims it and the program keeps running instead of stopping; if every block is kept reachable
  (e.g. stored into a live array), reclamation is impossible and it still stops — now on whichever
  iteration first can't fit alongside everything still reachable, rather than always the ninth.

## Troubleshooting

- **"Missing required Juno entry point":** set `<mainClass>` in the plugin configuration or pass
  `-Djuno.main=<fully-qualified-class-name>`.
- **`flash`/`monitor` can't find a port:** run `./mvnw juno:boards` and pass the port
  explicitly with `-Djuno.port=...` when more than one matching board is attached.
- **Uploaded sketch targets the wrong board variant:** pass `-Djuno.fqbn=...` to override the FQBN
  Juno derived from the entry point's `@Board` annotation; the plugin logs a warning whenever an
  override changes the effective target.
- **"@Board declares multiple boards ...; pass the target board explicitly":** the entry point's
  `@Board` lists more than one board (e.g. `@Board({ArduinoUnoR4WiFiBoard.class, ArduinoNanoEsp32Board.class})`);
  add `-Djuno.board=<id>` naming one of them, as printed in the error.
|}
