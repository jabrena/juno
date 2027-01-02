package io.github.jabrena.juno.board;

import io.github.jabrena.juno.CompileException;

/**
 * The instruction set an {@link ArduinoCore} runs generated code on, which picks the code generator: the UNO R4's
 * Cortex-M4, the Pico 2 W's Cortex-M33 and the Portenta H7's Cortex-M7 share one Thumb-2 backend, the UNO R3's ATmega328P has its own AVR one,
 * the Nano ESP32's ESP32-S3 an Xtensa one, and the CoreP4X's ESP32-P4 a RISC-V one.
 *
 * @since 0.1.0
 */
public enum Architecture {
    /** ARMv7-M/ARMv8-M Thumb-2: 32-bit registers and pointers. */
    THUMB2("experimental Thumb-2 assembly backend"),
    /** 8-bit AVR (the ATmega328P): 16-bit pointers, and a toolchain whose {@code int} and {@code double} are narrower than Java's. */
    AVR("AVR assembly backend (UNO R3)"),
    /** Xtensa LX7 with the windowed-register ABI: 32-bit registers and pointers. */
    XTENSA("Xtensa assembly backend (Nano ESP32)"),
    /** 32-bit RISC-V (the ESP32-P4) with the {@code ilp32f} ABI: 32-bit registers and pointers, a single-precision FPU. */
    RISCV32("RISC-V assembly backend (M5Stack CoreP4X)");

    private final String backendName;

    Architecture(String backendName) {
        this.backendName = backendName;
    }

    /**
     * The error for a program this architecture's backend or runtime cannot generate yet, so the code generator and the
     * runtime shim report it the same way without depending on each other.
     */
    public CompileException unsupported(String detail) {
        return new CompileException("The " + backendName + " does not support this yet: " + detail);
    }
}
