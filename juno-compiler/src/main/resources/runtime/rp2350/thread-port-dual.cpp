// ---- Juno threads: RP2350 dual-carrier port (arduino-pico built with FreeRTOS SMP). ----
// Like the ESP32's: each slot owns one FreeRTOS task pinned to a core, created the first time the slot is used and
// kept for every later thread in that slot, with its stack and TCB from the FreeRTOS heap and its baton static. main is arduino-pico's CORE0 task.
// The preemption tick is a hardware alarm per core (FreeRTOS owns SysTick); its handler finds the interrupted task's
// frame on the process stack.
#include <FreeRTOS.h>
#include <task.h>
#include <semphr.h>
#include <hardware/timer.h>
#include <hardware/sync.h>
#include <setjmp.h>

// A fixed table: the other carrier reads it without the runtime lock, so it must never move. A slot's task stack is
// only allocated once a thread uses the slot.
static constexpr uint32_t JUNO_INITIAL_SLOTS = ${JUNO_DUAL_CARRIER_SLOTS}u;
static constexpr uint32_t JUNO_SLOT_LIMIT = JUNO_INITIAL_SLOTS;
static constexpr bool JUNO_PORT_PINS = false;
static constexpr uint32_t JUNO_THREAD_STACK_BYTES = ${JUNO_THREAD_STACK_BYTES}u;
static constexpr uint32_t JUNO_THREAD_STACK_WORDS = JUNO_THREAD_STACK_BYTES / sizeof(StackType_t);
static constexpr uint32_t JUNO_TIME_SLICE_MILLIS = 1u;
static constexpr uint32_t JUNO_PORT_NO_CARRIER = 0xFFFFFFFFu;

extern "C" uint32_t juno_slot_carrier(uint32_t slot);
extern "C" bool juno_runtime_owned();
extern "C" void juno_runtime_enter();
extern "C" void juno_runtime_exit();
extern "C" void juno_java_pause();
extern "C" void juno_preempt_tick(uint32_t* frame);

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

// main's own task: arduino-pico runs setup() in a CORE0 task with a 4 KiB stack, which the entry point's stack
// zeroing alone would overrun. setup() hands the entry point over and parks for good.
static constexpr uint32_t JUNO_MAIN_STACK_WORDS = 16384u / sizeof(StackType_t);
static StackType_t juno_main_stack[JUNO_MAIN_STACK_WORDS] __attribute__((aligned(8)));
static StaticTask_t juno_main_tcb;

static void juno_main_entry(void* entry) {
  reinterpret_cast<void (*)()>(entry)();
  for (;;) vTaskDelay(portMAX_DELAY);
}

extern "C" void juno_launch_main(void (*entry)()) {
  xTaskCreateStaticAffinitySet(juno_main_entry, "juno-main", JUNO_MAIN_STACK_WORDS, reinterpret_cast<void*>(entry),
      uxTaskPriorityGet(nullptr), juno_main_stack, &juno_main_tcb, static_cast<UBaseType_t>(1u << 0));
  for (;;) vTaskDelay(portMAX_DELAY);
}

extern "C" uint32_t juno_port_carrier_id() {
  return get_core_num() & 1u;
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

// ---- The preemption tick: one hardware alarm per core, re-armed every time slice. ----
static int32_t juno_tick_alarms[2] = {-1, -1};

static void juno_tick_rearm(uint alarm) {
  hardware_alarm_set_target(alarm, make_timeout_time_us(JUNO_TIME_SLICE_MILLIS * 1000u));
}

// Interrupt context. Only an alarm taken straight from thread mode (no other handler active, so not in the middle of a
// FreeRTOS context switch) may redirect the interrupted task, whose frame is on the process stack.
static void juno_tick_callback(uint alarm) {
  juno_tick_rearm(alarm);
  volatile uint32_t* icsr = reinterpret_cast<volatile uint32_t*>(0xE000ED04u);
  if ((*icsr & (1u << 11)) == 0u) return;
  uint32_t* frame;
  __asm__ volatile("mrs %0, psp" : "=r"(frame));
  juno_preempt_tick(frame);
}

// Starts the tick on the calling core, once.
static void juno_port_preempt_start() {
  uint32_t core = juno_port_carrier_id();
  if (juno_tick_alarms[core] >= 0) return;
  int32_t alarm = hardware_alarm_claim_unused(true);
  juno_tick_alarms[core] = alarm;
  hardware_alarm_set_callback(static_cast<uint>(alarm), juno_tick_callback);
  juno_tick_rearm(static_cast<uint>(alarm));
}

static void juno_rp2350_entry(void* argument) {
  volatile uint32_t slot = static_cast<uint32_t>(reinterpret_cast<uintptr_t>(argument));
  juno_port_preempt_start();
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
  if (xTaskCreateAffinitySet(juno_rp2350_entry, "juno", JUNO_THREAD_STACK_WORDS,
          reinterpret_cast<void*>(static_cast<uintptr_t>(slot)), uxTaskPriorityGet(juno_main_task),
          static_cast<UBaseType_t>(1u << juno_dual_cores[slot]), &task) != pdPASS) {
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
      // main runs on the other carrier or is parked: its whole task stack below the entry frame is a root.
      if (juno_main_task == nullptr) return false;
      TaskStatus_t status;
      vTaskGetInfo(juno_main_task, &status, pdFALSE, eInvalid);
      *from = reinterpret_cast<const uint8_t*>(status.pxStackBase);
    }
    *to = reinterpret_cast<const uint8_t*>(juno_gc_stack_top);
    return true;
  }
  if (juno_dual_tasks[slot] == nullptr) return false;
  TaskStatus_t status;
  vTaskGetInfo(juno_dual_tasks[slot], &status, pdFALSE, eInvalid);
  const uint8_t* base = reinterpret_cast<const uint8_t*>(status.pxStackBase);
  *from = marker != nullptr ? marker : base;
  *to = base + JUNO_THREAD_STACK_BYTES;
  return true;
}

static void juno_port_check_stack(uint32_t slot) {
  static_cast<void>(slot);
}
