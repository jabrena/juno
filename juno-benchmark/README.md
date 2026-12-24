# Juno Benchmark

Cross-language performance benchmarks for Juno, based on
[FlintVN/ESP32-Perfomance](https://github.com/FlintVN/ESP32-Perfomance) (issue #690). Each implementation of the
same workloads has its own folder:

| Folder | Language | Platform |
|---|---|---|
| `Juno/` | Java | Juno (Maven module `juno-benchmark`; assembly backend, or `-Djuno.backend=llvm`) |
| `C-IDF/` | C | ESP-IDF v5.5 |
| `MicroPython/` | Python | MicroPython v1.26.0 |
| `NanoFramework/` | C# | .NET nanoFramework |

FlintJVM, which the original also compares, is not included.

## Workloads

| Name | What it does | Reported as |
|---|---|---|
| `for-loop` | 10,000,000 iterations of a counted `for` loop | milliseconds |
| `while-loop` | 10,000,000 iterations of a `while` loop | milliseconds |
| `gpio-toggle` | the built-in LED (Nano ESP32: D13, GPIO48) driven high and low by the CPU, 4 times per pass, 1,000,000 cycles | microseconds and Hz |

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
juno-benchmark/run-benchmarks.sh   # all, or name some: juno-asm juno-llvm c-idf micropython nanoframework
```

`juno-llvm` builds with `-Djuno.backend=llvm` and needs `JUNO_LLVM_HOME` set to an Espressif esp-clang; the workflow
takes it from the pinned `juno-llvm` image. The script builds one image per implementation, runs it, writes each log to `juno-benchmark/target/results/` and
prints the results table (also written to `target/results/RESULTS.md`):

- **Juno and C-IDF** boot on the same Espressif QEMU ESP32-S3 machine, pinned to the release that `juno-compiler`'s
  Xtensa conformance tests use. The Juno image is that harness itself (`juno-compiler/src/test/docker/xtensa`); the
  others are targets of `docker/Dockerfile`.
- **MicroPython** boots the classic ESP32 firmware on that QEMU's ESP32 machine, the chip of FlintVN's board: the
  ESP32-S3 firmware keeps its REPL on native USB, which QEMU does not model.
- **NanoFramework** is built with `dotnet msbuild` and the nanoFramework project system, then runs on `nanoclr`, the
  nanoFramework virtual device. It has no GPIO, so the toggle reports `n/a`.

QEMU and `nanoclr` run on the host CPU, so the times compare the implementations with each other on one host, not with
a real board. The `Benchmark` GitHub Actions workflow (`.github/workflows/benchmark.yml`) runs each implementation in
its own job and publishes the table as the run's summary. It runs on demand, and on pull requests that change this folder.

## Running on a board

The Juno version, on the Nano ESP32 (pass `-Djuno.port=<serial port>`, the USB serial port `juno:boards` lists):

```bash
./mvnw -f juno-benchmark/Juno/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark -Djuno.board=arduino-nano-esp32
sleep 30 | script -q benchmark.log ./mvnw -f juno-benchmark/Juno/pom.xml juno:monitor \
  -Djuno.board=arduino-nano-esp32 -Djuno.baudRate=115200
```

Add `-Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>` for the LLVM backend.

- **C-IDF:** `idf.py set-target esp32s3 && idf.py build flash monitor` from `C-IDF/`.
- **MicroPython:** `mpremote cp MicroPython/main.py :main.py + reset` (set `LED_PIN` for another board).
- **NanoFramework:** open `NanoFramework/LoopAndGpioBenchmark.sln` in Visual Studio with the nanoFramework extension
  and deploy it to a device flashed with `nanoff`; the output appears in the debugger's output window.
