# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.3.0] - 2027-01-02

### Added

- Added support for four boards: LILYGO T-Display-S3, M5Stack Chain Captain, M5Stack CoreP4X (RISC-V ESP32-P4), and Arduino UNO Q, which 0.1.0 had removed.
- Added an experimental LLVM backend, selected with `-Djuno.backend=llvm`, for all supported boards. The assembly backend remains the default.
- Added a first round of over-the-air (OTA) firmware updates with `MCU.getOta()`, supporting five boards: T-Display-S3, Cardputer, Chain Captain, CoreP4X, and Portenta H7. `juno:flash -Djuno.ota.host` can also flash over Wi-Fi to a program that is waiting for an update.
- Added `MCU.reboot(int millis)` to restart the board from a program.
- Added `MCU.getButtons()` for onboard push buttons: T-Display-S3 (two) and Chain Captain (three). It returns an empty array on the other boards.
- Added `MCU.getTouchScreen()` for the onboard multi-touch panel: CoreP4X.
- Added `MCU.getMicrophones()` for onboard microphones: Chain Captain (one) and CoreP4X (two, left and right).
- Added `MCU.getAccelerometer()` for the onboard accelerometer: Chain Captain and CoreP4X.
- Added `MCU.getGyroscope()` for the onboard gyroscope: Chain Captain and CoreP4X.
- Added `MCU.getRtc()` for the onboard battery-backed real-time clock: Chain Captain and CoreP4X.
- Added Wi-Fi scanning with `Wifi.scanNetworks()`, `STATUS_SSID_NOT_FOUND` for networks the radio cannot hear, and `Wifi.endAP()` to close the setup network after joining.
- Added a list of scanned networks to the Wi-Fi provisioning form, so the user can pick a network instead of typing its name.
- Added `QrCode`, which generates QR codes on the board for text, URLs, and Wi-Fi credentials, and draws them on any `Display`.
- Added Bluetooth LE scanning with `BluetoothLe.scan()`, which lists nearby devices with their name, address, signal strength, and manufacturer data: all boards except the UNO R3.
- Added Bluetooth LE advertising with `BluetoothLe.advertise()`: Nano ESP32, ESP32-CAM, Cardputer, Chain Captain, T-Display-S3, and Portenta H7.
- Added `BluetoothKeyboard`, which makes the board act as a Bluetooth LE keyboard: Nano ESP32, ESP32-CAM, Cardputer, Chain Captain, and T-Display-S3.
- Added `BluetoothHidHost`, which reads Bluetooth LE input devices such as joysticks and mice: CoreP4X and UNO Q.
- Added support for the VR-PARK Bluetooth joystick with `VrParkJoystick`, on the boards with `BluetoothHidHost`.
- Added control of Mould King 4.0 hubs with `RemoteMouldKing40`, on the boards with Bluetooth LE advertising.
- Added `PoweredUpMotor.rotateTo` for absolute positioning and `RemotePoweredUpHub.disableSensor`.
- Added primitive arrays in external memory on ESP32-S3 boards with PSRAM, the CoreP4X, and the Portenta H7.
- Added free internal memory on ESP32 boards, and external memory capacity and usage, to `BoardMemory`.
- Added streamed HTTP response bodies with `BodyHandlers.ofInputStream()`, request headers read from a buffer, Server-Sent Events, `HttpServer.stop(int)`, and keep-alive for HTTP/1.0 clients.
- Added SPKI certificate pinning with `SpkiPinningTrustManager`.
- Added `Exchanger` and `ArrayBlockingQueue` to the supported `java.util.concurrent` classes, so threads can swap values or pass them through a bounded queue.
- Added support for more Eclipse Collections primitive types: lists of every primitive type, `IntHashSet`, and `LongInterval`.
- Added record patterns, such as `o instanceof Point(int x, int y)`, for records that do not declare their own accessors.
- Added `BitSet`, and `Arrays.fill` and `Arrays.sort` for `int` arrays.
- Added support for the Grove Base Hat for Raspberry Pi with `GroveBaseHat`, on a Portenta H7 with the Portenta Hat Carrier.
- Added drivers for three Grove modules: the AS5600 magnetic rotary position sensor, the Dual Button, and the LoRa Radio 433/868 MHz.
- Added support for the M5Stack Cap LoRa-1262 with `CapLora1262`, on the Cardputer-Adv: LoRa messages with its SX1262 radio, and GPS position, time, and satellites.
- Added support for the JoyStick Shield V1.A with `JoystickShield`.
- Added USB host support on the Portenta H7, with the RPLIDAR A2 and S2.
- Added alternate I2C addresses for the BMI088.
- Added a CycloneDX SBOM of the Maven dependencies and a cryptographic bill of materials (CBOM) for each firmware.
- Added the sender's address to the syslog monitor in the Maven plugin.
- Added `juno-benchmark`, which compares Juno with other languages on the supported boards.

### Changed

- **Breaking:** Renamed the JEV1 decision-model format to JDM1. Files with the old header are rejected, so rebuild your models; the `Jev*` classes of `juno-dm` are now `Jdm*`.
- **Breaking:** Replaced `hardware.Psram` with `hardware.memory.ExternalMemory`, and moved `BoardMemory` to `hardware.memory`. The external memory statistics are now on `BoardMemory`.
- **Breaking:** Renamed `RcxRemoteControl` to `RemoteRcxControl`.
- **Breaking:** Replaced the `GroveBaseShield(Gpio)` constructor with `GroveBaseShield()` and `GroveBaseShield(Gpio, I2c, Uart)`.
- **Breaking:** Added methods to the `Wifi` interface, including `scanNetworks()` and `endAP()`. Your own implementations, such as test fakes, must add them.
- `WifiProvisioner` now serves its form with the JDK `HttpServer`. On the UNO R4 WiFi, programs that use it need `-Djuno.Xss=5120 -Djuno.Xmx=4096`.
- `juno:monitor` now releases DTR and RTS on the ESP32-CAM, so the board no longer needs a power cycle after each upload. Override this with `-Djuno.monitorDtr` and `-Djuno.monitorRts`.
- The Portenta H7 now gives its M7 core 1.5 MB of flash when a program runs on both cores.
- Improved the speed of threaded programs on the ESP32 and Cortex-M boards, and of HTTP server routing and idle keep-alive connections.

### Removed

- **Breaking:** Removed the `juno-models` artifact. The example models now live in `juno-examples`; link a model with `-Djuno.lm.model` or `-Djuno.dm.model`.

### Fixed

- Fixed static initializers that ran before the classes they depend on.
- Fixed `Serial.print(char)` and `println(char)`, which printed the numeric code instead of the character.
- Fixed programs that define their own `InputStream`, which halted the board.
- Fixed SD cards that were not mounted unless the program called `begin()`.
- Fixed the M5Stack Cardputer keyboard, which never registered a key press on the Cardputer ADV.
- Fixed ESP32 programs that stalled when no one read the USB serial port.
- Fixed HTTP and HTTPS servers that froze or stopped accepting clients after a client disconnected, and request waits that ended early when `millis()` wrapped around.
- Fixed ESP32 TLS handshakes that failed when internal memory was fragmented, by placing large TLS buffers in PSRAM.
- Fixed hangs and watchdog resets in the ESP32 thread runtime, and cancellation races when threads run on two cores.
- Fixed linking of large programs with the Xtensa assembly backend.
- Fixed corrupted data in the Portenta H7 external memory (SDRAM).
- Fixed Portenta H7 UDP receives that never ended, the UDP fallback from multicast to unicast, and `@Watchdog` programs that reset after their timeout.

### Security

- TLS connections now fail closed when certificate verification cannot be completed, with stricter trust-store handling and protection against clock rollback.
- The compiler now reports HTTPS programs that can fall back to plain HTTP.

## [0.2.0] - 2026-11-27

### Added

- Added a Maven BOM to manage the versions of Juno modules and dependencies.
- Added a Maven archetype for generating starter Juno projects, including a Blink entry point.
- Added release automation and JReleaser configuration for publishing Maven artifacts to Maven Central.

## [0.1.0] - 2026-11-26

### Added

- Added the Juno compiler and runtime for compiling a documented Java subset to board firmware, including primitive types, arrays, records, enums, exceptions, strings, lambdas, method references, and selected JDK APIs.
- Added board-side networking with `java.net`, HTTP/HTTPS clients and servers, JSON processing, TLS, SMTP/POP3S email, URI handling, and internet-backed time.
- Added structured concurrency, virtual threads, blocking concurrency primitives, preemptive scheduling, and dual-core execution on supported Portenta H7 boards.
- Added support for Arduino UNO R3, UNO R4 WiFi, Nano ESP32, Portenta H7, Raspberry Pi Pico 2 W, AI Thinker ESP32-CAM, M5Stack Cardputer, and their board-specific capabilities.
- Added hardware APIs for displays, LED matrices, touch input, cameras, IMUs, SD cards, Wi-Fi, USB host devices, Grove sensors, Arduino shields, and motor controllers.
- Added robotics APIs for navigation, obstacle detours, gyroscope-assisted driving, LEGO RCX, LEGO Power Functions, and LEGO Powered Up hubs.
- Added the Juno Maven plugin with compilation, verification, flashing, monitoring, board discovery, dependency installation, and secret provisioning goals.
- Added the JLM1 on-board language-model toolchain and runtime, and the JEV1 decision-model toolchain and runtime.
- Added Java, Kotlin, Scala, Groovy, and Clojure examples, conformance tests, emulator/toolchain verification, and a generated documentation site with API Javadocs.
- Added board-side resource loading, secure secret storage, mailbox applications, and TLS certificate loading from SD cards.

### Changed

- Unified board services behind the Arduino/MCU facade and reorganized the public API around hardware, robotics, remote, and utility packages.
- Introduced board-aware memory profiles, arena allocation, conservative garbage collection, watchdog support, and zero-allocation board APIs.
- Made assembly generation the compiler's primary backend and added Cortex-M4, Xtensa, and AVR code-generation paths with board capability validation.
- Expanded the release build with Maven Central metadata, source and Javadoc artifacts, detached GPG signatures, and Central Portal publishing configuration.
- Improved HTTP concurrency, ESP32 and Pico 2 W scheduling, Portenta TLS handshakes, safepoints, and runtime string handling.
- Added Maven Enforcer, Spotless, Error Prone, NullAway, Sonar, mutation testing, JaCoCo, architecture rules, and board/emulator integration checks.
- Expanded CI coverage for Arduino CLI, simavr, QEMU, Xtensa emulation, language examples, board matrices, Maven Central metadata, and generated documentation.

### Removed

- Removed Arduino UNO Q support.
- Removed UNO WiFi Rev2 support and UNO R3 network/Wi-Fi Shield support.
- Replaced direct environment-file and ATECC608 credential access with the board `SecretStore` API.

### Fixed

- Fixed RCX firmware download, infrared communication, motor control, tone handling, and remote-control behavior.
- Fixed HTTP server connections that never send a request, failed SMTP connection cleanup, StringBuilder result lifetime and size limits, and UNO R3 numeric-value limits.

[Unreleased]: https://github.com/jabrena/juno/compare/0.3.0...HEAD
[0.3.0]: https://github.com/jabrena/juno/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/jabrena/juno/compare/0.1.0...5d5b91db1
[0.1.0]: https://github.com/jabrena/juno/compare/0123da8fc...be8359ba1
