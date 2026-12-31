# Agent Quickstart Guide

## Your role

You are a senior Java engineer specializing in compiler and toolchain development for embedded systems, including ARM Thumb-2 assembly generation, for boards like Arduino UNO R4 WiFi and Arduino Portenta H7.

## Tech stack

- **Language:** Java, `maven.compiler.release=27`. Build/dev JDK is pinned
  to 27 via `.sdkmanrc` and CI (`.github/workflows/maven.yaml`).
- **Build:** Maven via the `./mvnw` wrapper (`.mvn/wrapper/maven-wrapper.properties`).
- **Test framework:** JUnit (Jupiter). `juno-compiler` also uses Testcontainers (test scope) for the opt-in `arduino-cli` and QEMU tests.
- **Architecture rules:** ArchUnit (test scope). `ApiArchitectureTest` keeps `juno-api` free of compiler and
  third-party code; `ExamplesArchitectureTest` keeps `juno-examples` on board-side artifacts and the JDK only;
  `RcxFirmwareArchitectureTest` keeps the RCX generator independent of `juno-api` and `juno-compiler`.
- **Nullness:** JSpecify (`provided` scope). Every `juno-api`, `juno-compiler`, `juno-third-parties/juno-rcx-firmware`,
  `juno-ai/*` and `juno-maven-plugin` package is `@NullMarked`; mark a value that can legitimately be absent `@Nullable`, and use
  `Objects.requireNonNull` for a
  lookup that must succeed by construction. NullAway (Error Prone, configured in the root `pom.xml`) enforces this at
  compile time in those modules and fails the build on a nullness error.
- **Build checks:** Spotless (formatting: imports as project/third-party, `java.*`, then static), the Maven
  Enforcer (JDK/Maven versions, dependency convergence) and `dependency:analyze-only` (no undeclared or unused
  dependencies) run on every `verify`; documented exceptions live in the poms.
- **External toolchain:** Arduino CLI with the `arduino:renesas_uno` (UNO R4 WiFi), `arduino:mbed_portenta`
  (Portenta H7), `arduino:zephyr` (UNO Q, linked with `link_mode=static`) and the other boards' cores, used to actually compile/upload generated sketches to real hardware; not a Maven dependency.
  The experimental LLVM backend uses installed binaries for local development, never Docker: Espressif's `esp-clang`
  is the toolchain for the ESP32 boards, Xtensa and RISC-V (CoreP4X), while UNO R4, UNO Q and Portenta H7 require a separate installed ARM-capable
  clang (upstream LLVM 22.1.4) selected with `-Djuno.llvm.home=<llvm-home>` (target `arm-none-eabi`; CPU `cortex-m4`
  for the UNO R4, `cortex-m33` for the UNO Q, `cortex-m7` for the Portenta H7, or `cortex-m4` for its two-carrier code, which the M4 also runs).
  An LLVM binary supporting Xtensa does not automatically support ARM.

## File structure

- `juno-api/` – the programming model programs compile against (`src/main/java/io/github/jabrena/juno/`: `hardware`,
  `remote`, `util`, `annotations`, `robotics`, `ai`); it has no dependency on the compiler.
- `juno-compiler/` – the compiler (`src/main/java/io/github/jabrena/juno/`: `classfile`, `bytecode`, `linker`,
  `backend`, …) plus its unit tests; depends on `juno-api`. A new `native` API method is declared in `juno-api`
  and needs entries in `IntrinsicRegistry` and `IntrinsicLowering` here, and the backend never branches on a
  specific board.
- `juno-maven-plugin/` – Maven goals (`juno:compile`, `verify`, `flash`, `monitor`) and their tests; tests use a
  fake process executor and never touch hardware.
- `juno-third-parties/juno-rcx-firmware/` – the independent H8/300 RCX firmware generator, its generated S-record and its generated
  Java image; it depends on neither `juno-api` nor `juno-compiler`.
- `juno-third-parties/juno-bearssl/` – BearSSL 0.6 (MIT), unmodified, as the Arduino library `JunoBearSSL`: the Maven
  plugin copies it beside the UNO Q's sketches and hands it to `arduino-cli --library` for the HTTPS server. Never edit
  the C sources.
- `juno-ai/` – the umbrella for every AI module that runs on the build machine; an aggregating pom with no
  classes of its own.
- `juno-ai/juno-lm/` – the independent JLM1 model builder: trains a character-level transformer (designed after TINY 2.1)
  from facts files in pure Java, quantizes and writes the JLM1 file (a header with the dimensions, context and
  alphabet, then signed-byte weights), runs it exactly as the board engine does, and converts TINY 2.1 TNY2 files; the tracked `juno-examples/src/main/resources/ai/lm/JUNO.BIN` is the model the language-model examples link with
  `-Djuno.lm.model` (`LanguageModel.begin()` links the file that option names; `juno-compiler` has no default model).
  It depends on neither `juno-api` nor `juno-compiler`.
- `juno-ai/juno-dm/` – the independent JDM1 decision-model core: trains, quantizes, encodes and runs JDM1 models
  (a learned evaluation over a feature vector) exactly as the board evaluator does. It depends on neither `juno-api`
  nor `juno-compiler`.
- `juno-examples/` – example programs buildable with `arduino-cli`, including the RCX firmware downloader; depends
  on `juno-api` and the generated image from `juno-third-parties/juno-rcx-firmware`. It also tracks the models the
  AI examples link: `JUNO.BIN` in `src/main/resources/ai/lm/` (`-Djuno.lm.model`) and the `.JDM1` files in
  `src/main/resources/ai/dm/` (`-Djuno.dm.model`), built with `juno-dm` by the datasets, oracles and factories in the
  `usecases.ai.dm` test package.
- `juno-benchmark/` – cross-language benchmarks (issue #690, after FlintVN/ESP32-Perfomance): the Juno program in the
  `Juno/` Maven module (board-side code, so the zero-allocation rules of `juno-examples` apply), the same workloads in
  `CPP-Arduino/`, `C-IDF/`, `Rust/`, `TinyGo/`, `MicroPython/`, `Espruino/` and `NanoFramework/`, and
  `run-benchmarks.sh` with `docker/`, which run each language in Docker on every emulated Juno board it supports
  (QEMU for the five ESP32 boards, the CoreP4X and the four Cortex-M boards, simavr for the UNO R3); the `Benchmark` workflow runs one
  job per language and publishes one results table per board.
- `juno-site/` – documentation site: edit prose in `src/main/resources/content/`, never hand-edit `docs/`. Images
  live once, in `src/main/resources/public/images/`; the README links to them there.
- `documentation/openspec/` – OpenSpec project, currently removed. Recreate it only when a requirement is complex
  enough to need an OpenSpec change: active changes then belong in `documentation/openspec/changes/`, and archived
  changes in `documentation/openspec/changes/archive/`. Never use the root-level `openspec/` directory.

## Code style

- **`juno-compiler`, the generators in `juno-third-parties/juno-rcx-firmware` and `juno-lm`, and `juno-maven-plugin` run on the build machine: write
  them object-oriented.** Behavior lives
  on objects that hold their collaborators as `final` fields, not in static utility classes (`lowering` is the
  reference: `MethodContext`, `OperandStack`, one lowerer per opcode group registered on an `OpcodeTable`). Prefer
  records and sealed interfaces for data, behavior on the type that owns the data (`IrInstruction.referencedValues()`),
  and patterns only where they remove real duplication (Strategy for `AsmBackend`, Template Method for the Mojos'
  `run()`, Command for the CLI). Keep `static` for `main`, constants, constant tables built at class initialization,
  and factory methods on value types (`Value.int32`, `Board.fromId`); use text blocks for multi-line strings. A
  refactoring must keep every example's generated `.S`, `Shim.cpp` and report byte-identical (see
  `skills/juno-debugging`). Skills `121`, `122`, `123`, `128`, `141` and `142` under `.claude/skills` hold the
  detailed guidance.
- **`juno-api`, the generated `RcxFirmwareImage`, and `juno-examples` run on the board: write them for zero
  allocation.** The board has one fixed
  arena (8 KiB on the UNO R4, 1 KiB on AVR, 64 KiB on the ESP32, Pico 2 W, UNO Q and Portenta boards) and no `OutOfMemoryError`, so the API stays `final` classes of static intrinsics over
  primitives and caller-owned buffers (`Gpio`, `I2c`, `Mouse`, `LedMatrix`, `Wifi`, `Clock`, `BoardModel` and `BoardMemory` are the exception: interfaces whose
  board instances come from `Arduino.getGpio()`/`Arduino.getI2c()`/`Arduino.getMouse()`/`Arduino.getLedMatrix()`/`Arduino.getWifi()`/`Arduino.getClock()`/`Arduino.getBoardModel()`/`Arduino.getBoardMemory()`, and `SdCard`, whose
  instances come from the `getSdCard()` of the shield holding the socket (`DataLoggerShield`, `TftTouchShield`,
  `LcdKeypadShield`, `NanoConnectorCarrier`), so code using them can be unit-tested with a mock), and an example allocates its buffers and objects once at startup and never
  inside its main loop. Follow `skills/juno-zero-allocation` when adding an API entry or an example,
  `skills/juno-debugging` when a program misbehaves between the source and the board, and
  `skills/juno-performance` when it is correct but too slow on the board.

## Commands

```bash
# Run the full test suite (unit tests + offline ASM/shim toolchain verification), all modules
./mvnw test

# Build all modules
./mvnw clean package

# Full verify, matching CI (.github/workflows/maven.yaml); also runs Spotless, the Enforcer and dependency analysis
./mvnw --batch-mode --no-transfer-progress verify -b turbo -T1C

# Fix formatting violations reported by spotless:check
./mvnw spotless:apply

# Coverage reports for every module (target/site/jacoco); fails if juno-compiler drops below coverage.level (80%)
./mvnw clean verify -Pjacoco

# Generate the juno-api module's Javadoc HTML into juno-api/target/reports/apidocs (local preview only: every release
# publishes the -javadoc.jar files to Maven Central, served by javadoc.io, so docs/ holds no Javadoc)
./mvnw -pl juno-api javadoc:javadoc

# Install reactor artifacts so the example module can resolve the development plugin
./mvnw install

# Regenerate the tracked RCX S-record and Java image on demand (run from the repository root)
./mvnw -pl juno-third-parties/juno-rcx-firmware compile
java -cp juno-third-parties/juno-rcx-firmware/target/classes io.github.jabrena.juno.backend.h8300.RcxRemoteFirmware

# Train JUNO.BIN on demand (the default build never trains; CI only compiles juno-lm). The command writes JUNO.BIN into
# juno-ai/juno-lm/target/lm, failing below 95% of the facts answered; copy it over
# juno-examples/src/main/resources/ai/lm/JUNO.BIN to make it the model the examples link with -Djuno.lm.model.
./mvnw -pl juno-ai/juno-lm -Plm-model process-classes -Dlm.steps=16000
java -cp juno-ai/juno-lm/target/classes io.github.jabrena.juno.lm.cli.JlmBuilder \
  ask juno-ai/juno-lm/target/lm/JUNO.BIN "What is Juno?"
# Convert a TINY 2.1 TNY2 model into JLM1, the only format the board engine reads
java -cp juno-ai/juno-lm/target/classes io.github.jabrena.juno.lm.cli.JlmBuilder convert TINY.BIN JUNO.BIN

# Generate Blink. The plugin has no default program: always pass -Djuno.main.
./mvnw -f juno-examples/pom.xml compile juno:compile -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi

# Generate an example with the experimental LLVM backend (Nano ESP32; the RISC-V CoreP4X is
# -Djuno.board=m5stack-core-p4x with the same toolchain). It needs the installed Espressif esp-clang;
# with JUNO_LLVM_HOME set, LlvmBackendTest also runs its real-toolchain cases
./mvnw -f juno-examples/pom.xml compile juno:compile -Djuno.main=io.github.jabrena.juno.language.IntBenchmark \
  -Djuno.board=arduino-nano-esp32 -Djuno.backend=llvm -Djuno.llvm.home=<esp-clang>

# Generate an example with the experimental LLVM backend (UNO R4 WiFi). It needs an installed ARM-capable clang;
# the backend adds the Renesas core ABI flags (-mfloat-abi=hard -mfpu=fpv4-sp-d16) for arm-none-eabi automatically.
# The UNO Q takes the same clang with -Djuno.board=arduino-uno-q (Zephyr core: -mfloat-abi=hard -mfpu=fpv5-sp-d16).
# With JUNO_RENESAS_LLVM_HOME set, LlvmBackendTest also runs its UNO R4, UNO Q and Portenta H7 real-toolchain cases.
./mvnw -f juno-examples/pom.xml compile juno:compile \
  -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink \
  -Djuno.board=arduino-uno-r4-wifi -Djuno.backend=llvm -Djuno.llvm.home=<arm-clang>

# The same for the Portenta H7 (Mbed core: -mfloat-abi=softfp, added automatically). A threaded program runs on both
# cores by default; -Djuno.carriers=1 keeps it on the Cortex-M7.
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.language.VirtualThreads \
  -Djuno.board=arduino-portenta-h7 -Djuno.backend=llvm -Djuno.llvm.home=<arm-clang>

# Generate Blink and compile it with the real Arduino toolchain (safe: does not touch hardware)
./mvnw -f juno-examples/pom.xml compile juno:verify -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi

# Select another example by fully qualified class name
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.serial.SerialCounter \
  -Djuno.board=arduino-uno-r4-wifi

# Compile the small API/shield fixtures (juno-compiler/src/test/arduino/programs) for each board with the real
# arduino-cli inside Docker (Testcontainers; needs Docker)
./mvnw -pl juno-compiler -am -Parduino-cli verify

# Run core-feature programs in Docker and compare their serial output with an OpenJDK run of the same source
# (Testcontainers; needs Docker): the Thumb-2 boards under QEMU, each on a machine with its CPU (-Djuno.qemuBoard=<id>
# runs one; arduino-cli builds for the emulated platform in src/test/docker/qemu/platform, not the board's own core), the UNO R3 on simavr, and one ESP32 board per run (Xtensa, or the RISC-V CoreP4X) on Espressif's QEMU
./mvnw -pl juno-compiler -am -Pqemu verify
./mvnw -pl juno-compiler -am -Psimavr verify
./mvnw -pl juno-compiler -am -Pxtensa verify -Djuno.xtensaBoard=lilygo-t-display-s3

# Flash the generated program; auto-detects one matching board, or accepts -Djuno.port=<PORT>
./mvnw -f juno-examples/pom.xml compile juno:flash -Djuno.main=io.github.jabrena.juno.api.hardware.gpio.Blink -Djuno.board=arduino-uno-r4-wifi

# Attach the serial monitor at 9600 baud (override with -Djuno.baudRate=<RATE>)
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi

# Live-preview the documentation site while editing juno-site/src/main/resources/content/*.md
./mvnw -f juno-site/pom.xml quarkus:dev

# Regenerate docs/ completely: wipes it and rebuilds the site in one command (see README's Documentation site
# section); the Javadoc is published with each release on javadoc.io, not into docs/
./mvnw clean verify -Psite

# Site-only change (juno-site content, templates, footer, CSS): regenerate docs/ without the unit suite, then run the
# site's own tests. The -Psite build does not need ./mvnw test; -DskipTests skips it for every module.
./mvnw clean verify -Psite -DskipTests
./mvnw -pl juno-site test

# Preview the site locally at the web root (docs/ itself has /juno baked in for GitHub Pages
# and 404s served plain — this overrides the prefix back to / and generates into
# juno-site/target/ instead, never docs/; see README's Previewing the site locally section)
./mvnw -f juno-site/pom.xml clean package quarkus:run -Dquarkus.http.root-path=/
jwebserver -d "$(pwd)/juno-site/target/roq" -p 8000   # then open http://127.0.0.1:8000/

# OpenSpec commands (only once documentation/openspec exists for a complex requirement): run them from documentation/
cd documentation
openspec list
openspec validate --all
openspec status --change <change-id>
openspec show <change-id>
cd ..
```

See [Getting Started](https://jabrena.github.io/juno/getting-started) for the full
`arduino-cli` install/build/upload walkthrough.

## Git workflow

- Commit messages follow Conventional Commits (`type(scope): summary`), matching the existing history
  (e.g. `feat(poc): Adding initial working example`). Types:
  - `feat` – a new feature (compiler capability, API, example).
  - `fix` – a bug fix.
  - `docs` – documentation only.
  - `style` – formatting, whitespace, no code change.
  - `refactor` – code change that neither fixes a bug nor adds a feature.
  - `perf` – a performance improvement.
  - `test` – adding or correcting tests.
  - `build` – build system or dependency changes (Maven, `pom.xml`).
  - `ci` – CI configuration (`.github/workflows`).
  - `chore` – maintenance that touches no source or tests.
  - `revert` – reverts a previous commit.
  Mark a breaking change with `!` after the type/scope (`feat(api)!: …`) or a `BREAKING CHANGE:` footer.
- Keep the subject line short and imperative; use the body to explain *why*, not *what* (the diff
  already shows what changed).
- One logical change per commit; avoid bundling unrelated compiler, example, and doc edits.
- Before the first change of a task, ask whether to work in the local workspace (a branch checked out in this
  repository's own folder) or in an isolated git worktree, unless the user has already said which. The local workspace
  suits a single agent, because the changes show up in the user's IDE at once; a worktree keeps several agents, or an
  agent and the user's own edits, apart.
- `main` is the primary branch; open PRs against it. Never force-push or rewrite shared history
  without explicit confirmation.

## Boundaries

- ✅ **Always do:** use OpenSpec only when a requirement's complexity calls for it; `documentation/openspec/` is
  currently removed, so recreate it then and create, update, validate, and archive the artifacts from
  `documentation/`, with the change at `documentation/openspec/changes/<change-id>/`. Never place changes under the
  root-level `openspec/` directory.
- ✅ **Always do:** upload to every board over USB serial, never over the network: pass `-Djuno.port=<serial port>`
  (the `/dev/cu.*` entry that `juno:boards` lists for the plugged-in board). The network address that
  `juno:boards` may also list needs interactive credentials that the Maven goal cannot provide.
- ✅ **Always do:** whenever you deploy an example to a board to test a feature, always follow `juno:flash`
  with `juno:monitor` (never raw `arduino-cli`) and check the serial output, or the example's observable hardware
  behavior when it intentionally has no serial output, against the expected result before calling the feature verified
  — an upload that succeeds proves nothing about behavior; serial examples must call `Serial.begin` and wait briefly
  before their first print, and the monitor needs a terminal (e.g.
  `sleep 12 | script -q log ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=<id>`); run
  `./mvnw test` before proposing changes that touch Java sources or a `pom.xml`; for documentation, image, and
  other non-Java/non-`pom.xml` changes, the full test suite is not required—run only the relevant validation (for a
  `juno-site` change that is `./mvnw clean verify -Psite -DskipTests` followed by `./mvnw -pl juno-site test`, and
  never a full `./mvnw test` just to regenerate the site);
  when touching `api/`, `linker/`,
  or `backend/`, add/extend a `JunoCompilerTest`/`GeneratedAsmToolchainTest` case and validate the
  affected example compiles end-to-end with `juno:verify` (`javac` → Juno →
  `arduino-cli compile --fqbn arduino:renesas_uno:unor4wifi`); keep generated assembly/shim output
  deterministic, and keep shim includes/helpers gated on actual usage where the backend already
  does so (`Mouse.h`/`WiFiS3.h`/`WiFiSSLClient.h`, HTTP/JSON/StringBuilder/runtime-string helpers —
  note `Arduino_LED_Matrix.h` and the Serial helpers are emitted unconditionally, not gated).
- ✅ **Always do:** when touching a JDK-shaped class (`juno-api/src/main/java/io/github/jabrena/juno/jdk/`, the
  board-side mirrors of `java.*`/`javax.*`/`com.sun.*`), run the JDK conformance tests before pushing:
  `./mvnw -pl juno-api test -Dtest='io.github.jabrena.juno.jdk.**'`. `JdkApiCompatibilityTest` fails on any public
  method the real JDK class lacks (its allowlist is intentionally empty), so put a Juno-only helper in
  `hardware.internal` instead of on the JDK class; when the change alters runtime behavior, also run the QEMU
  conformance suite (`./mvnw -pl juno-compiler -am -Pqemu verify`), which compares the board output with OpenJDK.
- ⚠️ **Ask first:** adding new Maven dependencies or plugins; expanding the accepted bytecode
  subset (`BytecodeDecoder`) or relaxing `Descriptor.usesOnlyV01Types`; bumping the required
  JDK/Maven version; uploading a sketch to a connected physical board; force-pushing or amending
  published commits.
- 🚫 **Never do:** hand-edit files under `build/`, `target/`, or `docs/` (regenerate them
  instead — edit `juno-site/src/main/resources/content/` for documentation prose); commit
  secrets, board serial identifiers as credentials, or other sensitive data; silently swallow an
  unsupported-opcode/intrinsic error instead of surfacing a `CompileException`; skip tests to get
  a change merged faster.
