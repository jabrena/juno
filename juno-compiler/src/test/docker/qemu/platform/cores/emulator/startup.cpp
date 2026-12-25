// Reset, the vector table and main(). On a board, loop() runs for ever; here the program is over after its first round,
// and the emulation ends through semihosting.
#include "Arduino.h"

void juno_emulator_clock_begin();

extern "C" {
extern uint32_t _sbss, _ebss, _estack;
uint32_t SystemCoreClock = F_CPU;
void __libc_init_array(void);
void _init(void) {}
void _fini(void) {}

// The real cores' service hook. Weak: the R4 shim defines its own.
__attribute__((weak)) void yield(void) {}
// The shim of a threaded program defines the real one.
__attribute__((weak)) void SysTick_Handler(void) {}
}

void juno_emulator_exit(int status) {
  Serial.flush();
  // SYS_EXIT with ADP_Stopped_ApplicationExit, or with ADP_Stopped_RunTimeErrorUnknown.
  register uint32_t operation __asm__("r0") = 0x18;
  register uint32_t reason __asm__("r1") = status == 0 ? 0x20026u : 0x20023u;
  __asm__ volatile("bkpt 0xAB" : "+r"(operation) : "r"(reason) : "memory");
  for (;;) {}
}

static void fault() {
  Serial.print("[juno-fault]\n");
  juno_emulator_exit(2);
}

extern "C" void Reset_Handler(void) {
  // CP10/CP11 full access: every board's core builds its sketch for the FPU.
  *reinterpret_cast<volatile uint32_t*>(0xE000ED88) |= 0xFu << 20;
  __asm__ volatile("dsb\n isb");
  for (uint32_t* word = &_sbss; word < &_ebss; ++word) *word = 0;
  juno_emulator_clock_begin();
  __libc_init_array();
  setup();
  loop();
  juno_emulator_exit(0);
}

__attribute__((section(".isr_vector"), used))
void (*const vector_table[16])(void) = {
    reinterpret_cast<void (*)(void)>(&_estack), Reset_Handler, fault, fault, fault, fault, fault, fault,
    fault, fault, fault, fault, fault, fault, fault, SysTick_Handler};
