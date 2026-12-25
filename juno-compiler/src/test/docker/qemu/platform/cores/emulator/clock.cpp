// The clock: the MPS2 FPGAIO block's free-running counter, prescaled to one tick per microsecond. It counts the
// machine's virtual time, so an interval is what the emulated CPU spent, not the host.
#include "Arduino.h"

static volatile uint32_t& fpgaio(uint32_t offset) {
  return *reinterpret_cast<volatile uint32_t*>(JUNO_FPGAIO_BASE + offset);
}
static constexpr uint32_t COUNTER = 0x18;
static constexpr uint32_t PRESCALE = 0x1C;

void juno_emulator_clock_begin() { fpgaio(PRESCALE) = F_CPU / 1000000u - 1u; }

extern "C" unsigned long micros(void) { return fpgaio(COUNTER); }

// The counter wraps every 71 minutes, so millis() counts the wraps it sees; an interrupt handler may call it too.
extern "C" unsigned long millis(void) {
  static uint32_t last = 0u;
  static uint32_t wraps = 0u;
  uint32_t primask;
  __asm__ volatile("mrs %0, primask\n cpsid i" : "=r"(primask));
  uint32_t now = fpgaio(COUNTER);
  if (now < last) wraps++;
  last = now;
  uint64_t elapsed = (static_cast<uint64_t>(wraps) << 32) | now;
  __asm__ volatile("msr primask, %0" : : "r"(primask));
  return static_cast<unsigned long>(elapsed / 1000u);
}

extern "C" void delayMicroseconds(unsigned int us) {
  uint32_t start = micros();
  while (static_cast<uint32_t>(micros()) - start < us) {}
}

extern "C" void delay(unsigned long ms) {
  for (; ms > 0u; ms--) delayMicroseconds(1000u);
}
