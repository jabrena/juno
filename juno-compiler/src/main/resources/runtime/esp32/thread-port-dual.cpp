// ---- Juno threads: ESP32 dual-carrier port. ----
// Each slot owns one FreeRTOS task pinned to a core, created the first time the slot is used and kept for every later
// thread in that slot: its stack and TCB come from the FreeRTOS heap and its baton is static, so no kernel object ever
// lives in the arena. A task parks on its baton between threads, and both carriers execute generated Java at the same
// time. Runtime entry points are serialized by the dual-core runtime lock.
#include <setjmp.h>

// A fixed table: the other carrier reads it without the runtime lock, so it must never move. A slot's task stack is
// only allocated once a thread uses the slot.
static constexpr uint32_t JUNO_INITIAL_SLOTS = ${JUNO_DUAL_CARRIER_SLOTS}u;
static constexpr uint32_t JUNO_SLOT_LIMIT = JUNO_INITIAL_SLOTS;
static constexpr bool JUNO_PORT_PINS = false;
static constexpr uint32_t JUNO_THREAD_STACK_BYTES = ${JUNO_THREAD_STACK_BYTES}u;
static constexpr uint32_t JUNO_TIME_SLICE_MILLIS = 1u;
static constexpr uint32_t JUNO_PORT_NO_CARRIER = 0xFFFFFFFFu;

extern "C" void yield(void);
extern "C" uint32_t juno_slot_carrier(uint32_t slot);
extern "C" bool juno_runtime_owned();
extern "C" void juno_runtime_enter();
extern "C" void juno_runtime_exit();
extern "C" void juno_java_pause();

struct JunoPortSlot {
  uint32_t unused;
};

static void juno_thread_body();
static void juno_carrier_vacate(uint32_t slot);
static bool juno_carrier_runs(uint32_t slot);

static StaticSemaphore_t juno_dual_baton_storage[JUNO_INITIAL_SLOTS];
static TaskHandle_t juno_dual_tasks[JUNO_INITIAL_SLOTS];
static SemaphoreHandle_t juno_dual_batons[JUNO_INITIAL_SLOTS];
static uint32_t juno_dual_cores[JUNO_INITIAL_SLOTS];
// A cancelled thread's task stops at its next safepoint or wake-up and restarts from its entry; until then its slot
// cannot take a new thread.
static volatile bool juno_dual_killed[JUNO_INITIAL_SLOTS];
static volatile uint32_t juno_dual_kills_pending = 0u;
static jmp_buf juno_dual_restart[JUNO_INITIAL_SLOTS];
static StaticSemaphore_t juno_main_baton_storage;
static SemaphoreHandle_t juno_main_baton = nullptr;
static TaskHandle_t juno_main_task = nullptr;

extern "C" uint32_t juno_port_carrier_id() {
  return static_cast<uint32_t>(xPortGetCoreID()) & 1u;
}

// Whether this carrier's time slice is over, asked at every safepoint before the runtime lock: each carrier keeps its
// own mark and only it reads or writes that mark, so the check needs no lock and no barrier. Taking a yes starts the
// next slice.
// The slice clock: the core's own cycle counter (${JUNO_CYCLE_COUNT_HEADER}, from the core's thread includes), one instruction to
// read. Each carrier compares only against the counter of the core it runs on, so two cores' counters are never mixed.
static uint32_t juno_slice_ticks_per_slice = 0u;

static inline uint32_t juno_slice_clock() {
  return ${JUNO_CYCLE_COUNT};
}

static inline uint32_t juno_slice_length() {
  if (juno_slice_ticks_per_slice == 0u) {
    juno_slice_ticks_per_slice = static_cast<uint32_t>(getCpuFrequencyMhz()) * 1000u * JUNO_TIME_SLICE_MILLIS;
  }
  return juno_slice_ticks_per_slice;
}
static uint32_t juno_slice_marks[2] = {};

static inline bool juno_port_slice_due() {
  uint32_t carrier = juno_port_carrier_id();
  uint32_t now = juno_slice_clock();
  if (now - juno_slice_marks[carrier] < juno_slice_length()) return false;
  juno_slice_marks[carrier] = now;
  return true;
}

// Whether a safepoint has no cancelled thread to stop and no slice to end, without changing anything. The slice length
// is zero until the first slice is measured, which sends that safepoint to the full check.
static inline bool juno_port_safepoint_idle() {
  return juno_dual_kills_pending == 0u
      && juno_slice_clock() - juno_slice_marks[juno_port_carrier_id()] < juno_slice_ticks_per_slice;
}

// FreeRTOS runs the idle task and other lower-priority work only while every Juno task on that core is blocked, and
// the Arduino core's task watchdog resets the board once core 0's idle task has not run for a few seconds. A carrier
// that computes without ever blocking therefore gives its core away for one tick every JUNO_BREATHE_INTERVAL_MILLIS,
// checked once a time slice is over and outside the runtime lock. A collection waits at most that tick for it.
static constexpr uint32_t JUNO_BREATHE_INTERVAL_MILLIS = 100u;
static uint32_t juno_breath_starts[2] = {};

// The clock is read here, after the switch: a thread resumed by a switch would otherwise bring the time from before
// it was switched out, which can be older than the last breath and would wrap into a breath at every slice.
static void juno_port_breathe() {
  uint32_t carrier = juno_port_carrier_id();
  if (static_cast<uint32_t>(millis()) - juno_breath_starts[carrier] < JUNO_BREATHE_INTERVAL_MILLIS) return;
  vTaskDelay(1);
  juno_breath_starts[carrier] = static_cast<uint32_t>(millis());
}

// The carrier a slot's task is pinned to, or JUNO_PORT_NO_CARRIER while the slot has no task yet.
static uint32_t juno_port_fixed_carrier(uint32_t slot) {
  return juno_dual_tasks[slot] != nullptr ? juno_dual_cores[slot] : JUNO_PORT_NO_CARRIER;
}

static bool juno_port_reusable(uint32_t slot) {
  return !juno_dual_killed[slot];
}

static SemaphoreHandle_t juno_port_baton(uint32_t slot) {
  return slot == 0u ? juno_main_baton : juno_dual_batons[slot];
}

// Lets the slot's task run: it is parked on its baton.
static void juno_port_start(uint32_t slot) {
  xSemaphoreGive(juno_port_baton(slot));
}

[[noreturn]] static void juno_port_die(uint32_t slot) {
  juno_java_pause();
  while (juno_runtime_owned()) juno_runtime_exit();
  longjmp(juno_dual_restart[slot], 1);
}

static uint32_t juno_port_task_slot() {
  TaskHandle_t self = xTaskGetCurrentTaskHandle();
  for (uint32_t slot = 1u; slot < JUNO_INITIAL_SLOTS; slot++) {
    if (juno_dual_tasks[slot] == self) return slot;
  }
  return 0u;
}

// Safepoints and idle waits: a cancelled thread stops here.
static void juno_port_check_killed() {
  if (juno_dual_kills_pending == 0u) return;
  uint32_t slot = juno_port_task_slot();
  if (slot != 0u && juno_dual_killed[slot]) juno_port_die(slot);
}

static void juno_esp32_entry(void* argument) {
  volatile uint32_t slot = static_cast<uint32_t>(reinterpret_cast<uintptr_t>(argument));
  if (setjmp(juno_dual_restart[slot]) != 0) {
    juno_carrier_vacate(slot);
    // A give that arrived while the cancelled thread was still running is stale.
    xSemaphoreTake(juno_dual_batons[slot], 0);
    juno_runtime_enter();
    juno_dual_killed[slot] = false;
    juno_dual_kills_pending--;
    juno_runtime_exit();
  }
  for (;;) {
    // A task waiting for its slot's next thread holds no runtime lock: a hold left over from the finished thread
    // would stop the other carrier for good (#635).
    while (juno_runtime_owned()) juno_runtime_exit();
    xSemaphoreTake(juno_dual_batons[slot], portMAX_DELAY);
    if (juno_dual_killed[slot]) juno_port_die(slot);
    if (!juno_carrier_runs(slot)) continue;
    juno_thread_body();
  }
}

static void juno_port_prepare(uint32_t slot) {
  if (juno_main_baton == nullptr) {
    juno_main_task = xTaskGetCurrentTaskHandle();
    juno_main_baton = xSemaphoreCreateBinaryStatic(&juno_main_baton_storage);
  }
  if (juno_dual_tasks[slot] != nullptr) return;
  juno_dual_cores[slot] = juno_slot_carrier(slot);
  juno_dual_batons[slot] = xSemaphoreCreateBinaryStatic(&juno_dual_baton_storage[slot]);
  TaskHandle_t task = nullptr;
  if (xTaskCreatePinnedToCore(juno_esp32_entry, "juno", JUNO_THREAD_STACK_BYTES,
          reinterpret_cast<void*>(static_cast<uintptr_t>(slot)), uxTaskPriorityGet(juno_main_task), &task,
          static_cast<BaseType_t>(juno_dual_cores[slot])) != pdPASS) {
    Serial.println("[juno-thread] cannot start virtual thread: no heap left for its task stack");
    juno_panic();
  }
  juno_dual_tasks[slot] = task;
}

// The thread may be running on the other core right now, so its task is never deleted: it stops itself.
static void juno_port_cancel(uint32_t slot) {
  if (juno_dual_tasks[slot] == nullptr || juno_dual_killed[slot]) return;
  juno_dual_killed[slot] = true;
  juno_dual_kills_pending++;
  xSemaphoreGive(juno_dual_batons[slot]);
}

static bool juno_port_runnable(uint32_t slot) {
  static_cast<void>(slot);
  return true;
}

// Parks the calling thread, whose carrier the scheduler has already handed on, until its carrier runs it again. A
// thread cancelled meanwhile stops here. The baton only wakes the task: one given late, to a thread cancelled in
// between, may reach the slot's next thread, so whose turn it is comes from the scheduler.
static void juno_port_park(uint32_t from) {
  do {
    xSemaphoreTake(juno_port_baton(from), portMAX_DELAY);
    if (from != 0u && juno_dual_killed[from]) juno_port_die(from);
  } while (!juno_carrier_runs(from));
}

static bool juno_port_live_range(uint32_t slot, const uint8_t* marker, const uint8_t** from, const uint8_t** to) {
  if (slot == 0u) {
    if (marker != nullptr) {
      *from = marker;
    } else {
      // main runs on the other carrier or is parked: its whole loop-task stack below the entry frame is a root.
      if (juno_main_task == nullptr) return false;
      *from = reinterpret_cast<const uint8_t*>(pxTaskGetStackStart(juno_main_task));
    }
    *to = reinterpret_cast<const uint8_t*>(juno_gc_stack_top);
    return true;
  }
  if (juno_dual_tasks[slot] == nullptr) return false;
  // ESP-IDF counts stack depth in bytes, from its lowest address.
  const uint8_t* base = reinterpret_cast<const uint8_t*>(pxTaskGetStackStart(juno_dual_tasks[slot]));
  *from = marker != nullptr ? marker : base;
  *to = base + JUNO_THREAD_STACK_BYTES;
  return true;
}

static void juno_port_check_stack(uint32_t slot) {
  static_cast<void>(slot);
}
