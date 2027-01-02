package io.github.jabrena.juno.board;

import java.util.List;
import java.util.Optional;

/**
 * The Arduino core a {@link Board} is built with. The core, not the board, decides how generated
 * code reaches the platform runtime (which {@code delay()}/{@code yield()} symbols are callable,
 * which bundled libraries exist) and how many carriers threads run on. Memory budgets are not a core property:
 * each {@link Board} declares its own {@link BoardMemoryProfile}.
 *
 * @since 0.1.0
 */
public enum ArduinoCore {
    /** {@code arduino:avr}: the classic UNO R3's ATmega328P core, with 2 KB of RAM. */
    CLASSIC_AVR("AVR", Architecture.AVR),
    /** {@code arduino:renesas_uno}: the UNO R4's classic, non-RTOS core. */
    RENESAS_UNO("Renesas", Architecture.THUMB2),
    /**
     * {@code arduino:esp32}: the Nano ESP32's FreeRTOS-based core, whose {@code pinMode}/{@code digitalWrite} are
     * macros mapping the board's printed pin numbers to ESP32-S3 GPIO numbers.
     */
    ESP32("ESP32", Architecture.XTENSA),
    /** {@code esp32:esp32}: the AI Thinker ESP32-CAM's original ESP32 core and GPIO numbering. */
    ESP32_CAM("ESP32-CAM", Architecture.XTENSA),
    /**
     * {@code m5stack:esp32}: the M5Stack Cardputer's ESP32-S3 core, built on ESP-IDF 5 rather than the Arduino-ESP32
     * 2.x line the Nano uses. Its runtime matches the Nano's, except that the task watchdog takes a configuration
     * structure instead of a timeout in seconds.
     */
    M5STACK_ESP32("M5Stack ESP32", Architecture.XTENSA),
    /** {@code m5stack:esp32}: the M5Stack Chain Captain's ESP32-S3 core and M5Unified device library. */
    M5STACK_CHAIN_CAPTAIN("M5Stack Chain Captain", Architecture.XTENSA),
    /**
     * {@code m5stack:esp32} built for the M5Stack CoreP4X: the same ESP-IDF 5 core on the ESP32-P4, whose two cores are
     * RISC-V and which has no radio of its own.
     */
    M5STACK_ESP32_P4("M5Stack ESP32-P4", Architecture.RISCV32),
    /**
     * {@code esp32:esp32} built for an ESP32-S3 board (the LILYGO T-Display-S3): Espressif's ESP-IDF 5 core, like the
     * ESP32-CAM's, with plain GPIO numbering and the S3's native USB serial.
     */
    ESP32_S3("ESP32-S3", Architecture.XTENSA),
    /**
     * {@code rp2040:rp2040}: Earle Philhower's arduino-pico core, built for the RP2350's Cortex-M33 on the Raspberry Pi
     * Pico 2 W. Published on its own Boards Manager index, not Arduino's.
     */
    RP2350("RP2350", Architecture.THUMB2),
    /** {@code arduino:mbed_portenta}: Arduino's Mbed-based Portenta H7 M7 core. */
    MBED_PORTENTA("Mbed Portenta", Architecture.THUMB2),
    /**
     * {@code arduino:zephyr}: the UNO Q's core. It provides its own {@code yield()} and inlines {@code delay()}/
     * {@code delayMicroseconds()}, so generated code must reach those through shim functions.
     */
    ZEPHYR("Zephyr", Architecture.THUMB2);

    private final String displayName;
    private final Architecture architecture;

    ArduinoCore(String displayName, Architecture architecture) {
        this.displayName = displayName;
        this.architecture = architecture;
    }

    /** The instruction set this core's boards run, which selects the code generator. */
    public Architecture architecture() {
        return architecture;
    }

    public String displayName() {
        return displayName;
    }

    /** The CPU LLVM ({@code -mcpu}) generates for, or empty when the LLVM backend does not target this core yet. */
    public Optional<String> llvmCpu() {
        return switch (this) {
            case CLASSIC_AVR -> Optional.of("atmega328p");
            case RENESAS_UNO -> Optional.of("cortex-m4");
            case RP2350, ZEPHYR -> Optional.of("cortex-m33");
            case MBED_PORTENTA -> Optional.of("cortex-m7");
            case ESP32, M5STACK_ESP32, M5STACK_CHAIN_CAPTAIN, ESP32_S3 -> Optional.of("esp32s3");
            case ESP32_CAM -> Optional.of("esp32");
            case M5STACK_ESP32_P4 -> Optional.of("esp32p4");
            default -> Optional.empty();
        };
    }

    /**
     * The CPU LLVM generates for when the program's threads run on {@code carrierCount} carriers. On the Portenta H7
     * the second carrier is the Cortex-M4, which runs the same code as the Cortex-M7 but has no double-precision FPU:
     * code for both cores is generated for the Cortex-M4, whose instructions the Cortex-M7 also runs.
     */
    public Optional<String> llvmCpu(int carrierCount) {
        return this == MBED_PORTENTA && carrierCount > 1 ? Optional.of("cortex-m4") : llvmCpu();
    }

    /**
     * The floating-point ABI and FPU options clang needs so its object links with the core's own objects: the
     * Renesas core is built for the hard-float Cortex-M4 ABI, the RP2350 core for {@code softfp} with its Cortex-M33
     * single-precision FPU, the UNO Q's Zephyr core for {@code hard} with the same FPU, the Portenta H7's Mbed core
     * for {@code softfp} with the Cortex-M7's double-precision FPU, or with two carriers the Cortex-M4's
     * single-precision one. The ESP32-P4 core passes floats in FP registers ({@code ilp32f}). None elsewhere.
     */
    public List<String> llvmFloatOptions(int carrierCount) {
        return switch (this) {
            case RENESAS_UNO -> List.of("-mfloat-abi=hard", "-mfpu=fpv4-sp-d16");
            case RP2350 -> List.of("-mfloat-abi=softfp", "-mfpu=fpv5-sp-d16");
            case ZEPHYR -> List.of("-mfloat-abi=hard", "-mfpu=fpv5-sp-d16");
            case MBED_PORTENTA -> List.of("-mfloat-abi=softfp", carrierCount > 1 ? "-mfpu=fpv4-sp-d16" : "-mfpu=fpv5-d16");
            case M5STACK_ESP32_P4 -> List.of("-mabi=ilp32f");
            default -> List.of();
        };
    }

    /** The LLVM target triple for this core, or empty when the LLVM backend does not target it yet. */
    public Optional<String> llvmTriple() {
        return switch (this) {
            case CLASSIC_AVR -> Optional.of("avr");
            case RENESAS_UNO, RP2350, MBED_PORTENTA, ZEPHYR -> Optional.of("arm-none-eabi");
            case ESP32, ESP32_CAM, M5STACK_ESP32, M5STACK_CHAIN_CAPTAIN, ESP32_S3 -> Optional.of("xtensa-esp-elf");
            case M5STACK_ESP32_P4 -> Optional.of("riscv32-esp-elf");
            default -> Optional.empty();
        };
    }

    /** Number of physical carriers available to a runtime built for this core: the most {@code juno.carriers} accepts. */
    public int carrierCount() {
        return switch (this) {
            case ESP32, ESP32_CAM, M5STACK_ESP32, M5STACK_CHAIN_CAPTAIN, M5STACK_ESP32_P4, ESP32_S3, RP2350, MBED_PORTENTA -> 2;
            default -> 1;
        };
    }

}
