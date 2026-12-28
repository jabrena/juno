// Linked into the emulator build of the M5Stack CoreP4X only (run.sh adds it with -Wl,--wrap=xt_unhandled_exception).
// ESP-IDF leaves the ESP32-P4's FPU off until a task's next float instruction traps, and turns it on when CSR 0x7F0
// names the FPU as the reason. Espressif's QEMU sets that reason for float arithmetic, loads and stores, but not for an
// access to the float control register, which the ROM's double-precision routines read (frrm) and write (csrs fflags):
// such a program dies of an illegal instruction. The hardware reports the reason for both kinds. Here the access is
// answered instead of the panic: Java never changes the rounding mode, whose value is 0, and never sees the exception
// flags. Any other exception still reaches the core's panic handler.
#include <stdint.h>

// The saved context: the program counter, x1 to x31, then mstatus, mtvec, mcause and mtval.
enum { FRAME_PC = 0, FRAME_STATUS = 32, FRAME_VALUE = 35 };

extern "C" void __real_xt_unhandled_exception(uint32_t* frame);

extern "C" void __attribute__((section(".iram1.emulator_fpu"))) __wrap_xt_unhandled_exception(uint32_t* frame) {
    uint32_t instruction = frame[FRAME_VALUE];
    uint32_t csr = instruction >> 20;
    bool csrAccess = (instruction & 0x7fu) == 0x73u && (instruction & 0x3000u) != 0u;
    bool fpuOff = (frame[FRAME_STATUS] & 0x6000u) == 0u;
    if (csrAccess && fpuOff && csr >= 1u && csr <= 3u) {
        uint32_t target = (instruction >> 7) & 31u;
        if (target != 0u) frame[target] = 0u;
        frame[FRAME_PC] += 4u;
        return;
    }
    __real_xt_unhandled_exception(frame);
}
