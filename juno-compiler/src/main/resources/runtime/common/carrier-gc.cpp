// ---- Stop-the-world collection across carriers. ----
// The collector runs on one carrier while it holds the runtime lock. Every other carrier must not run Java meanwhile:
// it could change a reference the collector has already scanned, or keep one only in a register. A carrier publishes
// whether it runs Java; the collector waits until each other carrier is out of Java or parked, and a parked carrier
// first spills its registers onto its stack, which the collector scans as a whole. On Xtensa the spill comes from
// xtensa/hal.h, which the core's thread includes bring.

extern "C" uint32_t juno_port_carrier_id();
extern "C" void juno_runtime_enter();
extern "C" void juno_runtime_exit();
extern "C" bool juno_runtime_owned();
extern "C" volatile uint8_t juno_safepoint_armed[4];
static void juno_port_check_killed();

${JUNO_CARRIER_GC_STATE}

static void juno_carrier_park() {
  ${JUNO_REGISTER_SPILL}
  uint32_t carrier = juno_port_carrier_id();
  // The next collection may start before this carrier says it is running again, and would then take it for parked:
  // it looks once more after saying so.
  do {
    juno_carrier_parked[carrier] = 1u;
    __sync_synchronize();
    while (juno_gc_stopping) {
    }
    __sync_synchronize();
    juno_carrier_parked[carrier] = 0u;
    __sync_synchronize();
  } while (juno_gc_stopping);
}

// This carrier is about to run Java: it waits for a collection in progress to finish first.
extern "C" void juno_java_resume() {
  uint32_t carrier = juno_port_carrier_id();
  for (;;) {
    juno_carrier_in_java[carrier] = 1u;
    __sync_synchronize();
    if (!juno_gc_stopping) return;
    juno_carrier_in_java[carrier] = 0u;
    __sync_synchronize();
    while (juno_gc_stopping) {
    }
  }
}

// This carrier stops running Java (it enters the runtime, or its thread ends). The collector then scans its stack
// without waiting for it, so code that keeps references in registers spills them onto the stack first.
extern "C" void juno_java_pause() {
${JUNO_JAVA_PAUSE_SPILL}  __sync_synchronize();
  juno_carrier_in_java[juno_port_carrier_id()] = 0u;
}

// Generated code's lock bracket around a runtime call. A thread cancelled while it waited for the lock stops here:
// what it owned was released already, so it must not take a monitor or change its freed slot any more.
extern "C" void juno_java_leave() {
  juno_java_pause();
  juno_runtime_enter();
  juno_port_check_killed();
}

extern "C" void juno_java_return() {
  juno_runtime_exit();
  juno_java_resume();
}

// The runtime calls back into Java from inside a runtime call: the Java runs without the runtime lock and marked in
// Java, as anywhere else, and the lock comes back at the depth the runtime held it.
extern "C" uint32_t juno_java_callback_begin() {
  uint32_t depth = 0u;
  while (juno_runtime_owned()) {
    juno_runtime_exit();
    depth++;
  }
  juno_java_resume();
  return depth;
}

extern "C" void juno_java_callback_end(uint32_t depth) {
  juno_java_pause();
  while (depth-- > 0u) juno_runtime_enter();
}

// A safepoint in generated code: park while another carrier collects.
static void juno_gc_safepoint() {
  if (juno_gc_stopping) juno_carrier_park();
}

// A carrier waiting for the runtime lock may run Java (an allocation or a wide field access): it parks while the
// lock holder collects.
static void juno_gc_lock_wait() {
  if (juno_gc_stopping) juno_carrier_park();
}

// Called by the collector with the runtime lock held.
static void juno_gc_stop_world() {
  juno_gc_stopping = true;
  juno_safepoint_armed[1] = 1u;
  __sync_synchronize();
  uint32_t self = juno_port_carrier_id();
  for (uint32_t carrier = 0u; carrier < ${JUNO_CARRIER_COUNT}u; carrier++) {
    if (carrier == self) continue;
    while (juno_carrier_in_java[carrier] != 0u && juno_carrier_parked[carrier] == 0u) {
      __sync_synchronize();
    }
  }
  __sync_synchronize();${JUNO_WORLD_STOPPED}
}

static void juno_gc_resume_world() {
  __sync_synchronize();
  juno_safepoint_armed[1] = 0u;
  juno_gc_stopping = false;
  __sync_synchronize();
}
