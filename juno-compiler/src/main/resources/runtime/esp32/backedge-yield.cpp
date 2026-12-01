// A loop backedge hands the CPU to FreeRTOS's other ready tasks at most once a millisecond: yield() is a scheduler
// pass, and paying it on every iteration dominated tight loops (issues #444 and #531). The slice clock is the core's
// cycle counter, read with one instruction; the loop task stays on one core, so it is never compared across cores.
extern "C" void yield(void);
static uint32_t juno_backedge_mark = 0u;
static uint32_t juno_backedge_ticks = 0u;

extern "C" void juno_backedge_yield() {
  uint32_t now;
  __asm__ __volatile__("rsr %0, ccount" : "=a"(now));
  if (juno_backedge_ticks == 0u) juno_backedge_ticks = static_cast<uint32_t>(getCpuFrequencyMhz()) * 1000u;
  if (now - juno_backedge_mark < juno_backedge_ticks) return;
  juno_backedge_mark = now;
  yield();
}
