# Juno Benchmark

Cross-language performance benchmarks for Juno, based on
[FlintVN/ESP32-Perfomance](https://github.com/FlintVN/ESP32-Perfomance) (issue #690). Each implementation of the
same workloads has its own folder:

| Folder | Language | Platform |
|---|---|---|
| `Juno/` | Java | Juno (Maven module `juno-benchmark`), ASM and LLVM backends |
| `CPP-Arduino/` | C++ | the Arduino core Juno's programs build on |
| `C-IDF/` | C | ESP-IDF v5.5 (v5.5.4 on the CoreP4X) |
| `Rust/` | Rust | esp-hal 1.2 (no_std) |
| `TinyGo/` | Go | TinyGo 0.45 |
| `MicroPython/` | Python | MicroPython v1.29.0 |
| `Espruino/` | JavaScript | Espruino 2v29 (not benchmarked: does not boot under QEMU, see below) |
| `NanoFramework/` | C# | .NET nanoFramework (not benchmarked: does not run under QEMU, see below) |

FlintJVM, which the original also compares, is not included.

## Workloads

| Name | What it does | Reported as |
|---|---|---|
| `for-loop` | 10,000,000 iterations of a counted `for` loop | milliseconds |
| `while-loop` | 10,000,000 iterations of a `while` loop | milliseconds |
| `gpio-toggle` | the built-in LED (Nano ESP32: D13, GPIO48; the CoreP4X has none, so G39 of its M5-Bus) driven high and low by the CPU, 4 times per pass, 1,000,000 cycles | microseconds and Hz |

The original loops have empty bodies. Only an interpreter runs an empty loop; an optimizing compiler (Juno's
optimizer, `clang -O2`, `gcc -O2`) deletes it. So every iteration here writes a `volatile` field (Java), a
`volatile` global (C), a static field (C#: nanoFramework has no `volatile` and interprets IL) or a module global
(MicroPython), and every implementation runs all 10,000,000 iterations.
Each program measures the GPIO frequency itself from the elapsed microseconds; an oscilloscope on the LED pin shows
the same signal.

Every program prints one line per workload, `<name> <count> <value><unit>`, and repeats a round every 5 seconds:

```
Juno loop and GPIO benchmark round 1
for-loop 10000000 1540ms
while-loop 10000000 1546ms
gpio-toggle 1000000 2068111us
gpio-frequency 483533Hz
```

## Running in Docker

```bash
./mvnw install -DskipTests
juno-benchmark/run-benchmarks.sh juno-asm juno-llvm cpp-arduino c-idf rust tinygo micropython
juno-benchmark/run-benchmarks.sh --boards "arduino-nano-esp32 arduino-uno-r3" juno-asm   # only some boards
```

Each language runs on every Juno board it supports under emulation (`docker/boards.sh`):

| Board | Emulator | Languages |
|---|---|---|
| Arduino Nano ESP32 (ESP32-S3) | Espressif QEMU | Juno, C++, C, Rust, TinyGo, MicroPython |
| M5Stack Cardputer (ESP32-S3) | Espressif QEMU | Juno, C++, C, Rust, TinyGo, MicroPython |
| LILYGO T-Display-S3 (ESP32-S3) | Espressif QEMU | Juno, C++, C, Rust, TinyGo, MicroPython |
| M5Stack Chain Captain (ESP32-S3) | Espressif QEMU | Juno, C++, C, Rust, TinyGo, MicroPython |
| AI Thinker ESP32-CAM (ESP32) | Espressif QEMU | Juno, C++, C, Rust, TinyGo, MicroPython |
| M5Stack CoreP4X (ESP32-P4, RISC-V) | Espressif QEMU | Juno, C++, C, TinyGo, MicroPython |
| Arduino UNO R3 (ATmega328P) | simavr | Juno, C++, TinyGo |
| Arduino UNO R4 WiFi (Cortex-M4) | QEMU `mps2-an386` | Juno, C++, TinyGo |
| Arduino UNO Q (Cortex-M33) | QEMU `mps2-an505` | Juno, C++, TinyGo, MicroPython |
| Arduino Portenta H7 (Cortex-M7) | QEMU `mps2-an500` | Juno, C++, MicroPython |
| Raspberry Pi Pico 2 W (Cortex-M33) | QEMU `mps2-an505` | Juno, C++, TinyGo, MicroPython |

On the ESP32 boards and the UNO R3, each language drives the LED Juno uses on the board. No emulator models the last
four boards, so their sketches build for the small Arduino platform of Juno's Thumb-2 conformance harness
(`juno-compiler/src/test/docker/qemu`), not for the board's own core. Its machines share only the board's CPU: the
pins are kept in memory and the clock counts instructions.

- **Juno and C++** build ESP32 sketches in the `juno-xtensa` image, the conformance harness that `maven.yaml`
  publishes (`JUNO_XTENSA_IMAGE`; built locally when unset), and UNO R3 sketches in the `avr` target of
  `docker/Dockerfile`. The Cortex-M boards use the `juno-qemu` image (`JUNO_QEMU_IMAGE`; built locally when unset).
  `juno-llvm` needs `JUNO_LLVM_HOME` (Espressif's esp-clang) for the ESP32 boards and the CoreP4X, and
  `JUNO_AVR_LLVM_HOME` (the upstream LLVM release, with its AVR and ARM targets) for the UNO R3 and the Cortex-M
  boards.
- **C, Rust, TinyGo and MicroPython** run in the targets of `docker/Dockerfile`
  (`BENCHMARK_IMAGE_TEMPLATE`; built locally when unset). The runner scripts in `docker/` are mounted, never baked in.
- **TinyGo** has a target for every board but the Portenta H7. On the UNO R4 WiFi, UNO Q and Pico 2 W, which no
  emulator models, the program is built for the QEMU machine with their CPU: `docker/tinygo-mps2` adds that machine's
  clock, console and in-memory pins to TinyGo.
- **MicroPython** has no port for the UNO R3 or the UNO R4 WiFi. The ESP32 and ESP32-S3 boards boot the released
  firmware; on the ESP32-S3 its ADC calibration, which never ends under QEMU, is patched out
  (`docker/micropython/skip-adc-calibration.py`), and the flash image is 16 MiB on every board. The CoreP4X's firmware
  is built from source, because the released one refuses the chip revision QEMU emulates. The Portenta H7, UNO Q and
  Pico 2 W run MicroPython's own QEMU port, with the board and the in-memory `Pin` of `docker/micropython`.
- **Rust** is paused in the workflow, which has no Rust job for now: on the ESP32-S3 boards the esp-hal program
  prints nothing after the bootloader loads it under QEMU, while it runs on the ESP32-CAM (built with
  `ESP_HAL_CONFIG_MIN_CHIP_REVISION=0`, since QEMU's ESP32 reports chip revision v0.0). `run-benchmarks.sh rust`
  still runs it locally.
- **Espruino** is n/a on every board, and the workflow has no Espruino job. Its published ESP32 firmware starts the
  Bluetooth controller at boot, which QEMU does not model, and crashes. The `espruino` target of `docker/Dockerfile`
  builds 2v29 from source without Bluetooth, with Wi-Fi off at start-up and, on the ESP32-S3, its console on UART0,
  but that firmware still asserts right after its banner on the ESP32-S3 boards and, without PSRAM, fails to allocate
  its variable store on the ESP32-CAM, so the REPL never starts. `run-benchmarks.sh --boards "<id>" espruino` runs it
  again, to try a new build.
- **NanoFramework** is n/a on every board, and the workflow has no nanoFramework job. The `nanoframework` target of
  `docker/Dockerfile` builds the program with `dotnet msbuild` and writes its `.pe` assemblies into the deployment
  partition of the board's prebuilt firmware (`ESP32_REV0`, `ESP32_S3_OCTAL`, `ESP32_S3_QUAD` or `ESP32_S3_MIN`), and
  the image flashes, but the firmware starts Wi-Fi at boot: on the ESP32-CAM it faults on the Wi-Fi MAC registers
  (`0x60033c00`), which QEMU does not model, and the ESP32-S3 firmware prints nothing on UART0 after the bootloader.
  `run-benchmarks.sh --boards "<id>" nanoframework` runs it again, to try another firmware.

QEMU runs the ESP32 boards on the host CPU: those times compare the implementations with each other on one host, not with a real
board, and QEMU does not model what tells boards of the same chip apart (clock, flash cache, PSRAM). simavr
simulates the ATmega328P cycle by cycle at 16 MHz, so the UNO R3 times are the board's own.

On the UNO R4 WiFi, UNO Q, Portenta H7 and Pico 2 W the clock advances 16 ns per executed instruction, so a time is an
instruction count (milliseconds x 62,500) and is the same on every run and host. It compares implementations on one
board. It says nothing about the board's speed: a 480 MHz Portenta H7 and a 48 MHz UNO R4 advance at the same rate, and
the GPIO frequency is the cost of the call, not of a pin. Run the benchmark on the board for real timings.

The CoreP4X runs on Espressif's QEMU like the other ESP32 boards, but its clock also counts instructions, 8 ns each
(milliseconds x 125,000): on the host's clock, the interrupt watchdog fires while the second core starts. C
uses ESP-IDF v5.5.4 there, because QEMU emulates a revision 3 ESP32-P4, which v5.5 does not build for. Rust
does not run on it here: its image holds no emulator for the ESP32-P4.

The UNO Q's emulated core has an empty `yield()`. Juno calls it on every loop pass, and on
the real board a pass took about 1.4 µs, so do not read the emulated times as the board's.

The `Benchmark` GitHub Actions workflow (`.github/workflows/benchmark.yml`) runs each language in its own job, on every
board it supports, each board in its own folded section of the job log. The run's summary starts with a coverage table
(every language against all eleven Juno boards: passed, failed or not supported), then one results table
per board. It runs on pull requests that change this
folder, on demand, and nightly from `maven.yaml`, which passes it the `juno-xtensa`, `juno-qemu`, `juno-llvm` and `juno-llvm-avr`
images it has just published. The other toolchain images are published to ghcr under a tag derived from
`docker/Dockerfile`, so later runs pull them.

## Running on a board

The Juno version, on the Nano ESP32 (pass `-Djuno.port=<serial port>`, the USB serial port `juno:boards` lists):

```bash
./mvnw -f juno-benchmark/Juno/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark -Djuno.board=arduino-nano-esp32
sleep 30 | script -q benchmark.log ./mvnw -f juno-benchmark/Juno/pom.xml juno:monitor \
  -Djuno.board=arduino-nano-esp32 -Djuno.baudRate=115200
```

Add `-Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>` for the LLVM backend.

On the CoreP4X, which has no built-in LED, the main class is `CoreP4xLoopAndGpioBenchmark`.

- **C++:** `arduino-cli compile --fqbn arduino:esp32:nano_nora CPP-Arduino/LoopAndGpioBenchmark`, then upload.
- **C-IDF:** `idf.py set-target esp32s3 && idf.py build flash monitor` from `C-IDF/`.
- **Rust:** `cargo run --release --target xtensa-esp32s3-none-elf --features esp32s3` from `Rust/` (with espup and
  espflash; switch esp-println to `jtag-serial` for the Nano's USB port).
- **TinyGo:** `tinygo flash -target=esp32s3-generic .` from `TinyGo/`.
- **Espruino:** send `Espruino/main.js` with the Espruino Web IDE.
- **MicroPython:** `mpremote cp MicroPython/main.py :main.py + reset` (set `LED_PIN` for another board).
- **NanoFramework:** open `NanoFramework/LoopAndGpioBenchmark.sln` in Visual Studio with the nanoFramework extension
  and deploy it to a device flashed with `nanoff`; the output appears in the debugger's output window.
