package io.github.jabrena.juno.backend.runtime;

/**
 * The carrier-dependent parts of the common scheduler template ({@code common/thread-scheduler.cpp}). One carrier
 * keeps the original single-core text byte for byte; several carriers index the per-carrier state by
 * {@code juno_port_carrier_id()}, place new threads on the least-loaded carrier and bracket the scheduler's own entry
 * points with the runtime lock.
 *
 * @since 0.1.0
 */
sealed interface SchedulerCarriers {
    static SchedulerCarriers of(int carrierCount) {
        return carrierCount == 1 ? new Single() : new Multiple(carrierCount);
    }

    /** The code that starts the preemption tick on first use: once per board, or once per carrier. */
    String startPreemption();

    /**
     * Fills the template's carrier placeholders.
     *
     * @param carrierLoad the statements that load a thread's own state into its carrier's per-carrier state
     * @param delayFunction the core's millisecond delay, for the waits the carrier code adds
     */
    String apply(String template, String carrierLoad, String delayFunction);

    record Single() implements SchedulerCarriers {
        @Override
        public String startPreemption() {
            return """
                      static bool juno_preempt_started = false;
                      if (!juno_preempt_started) {
                        juno_preempt_started = true;
                        juno_port_preempt_start();
                      }""";
        }

        @Override
        public String apply(String template, String carrierLoad, String delayFunction) {
            return template.replace("${JUNO_CURRENT_SLOT_DECLARATION}", "static uint32_t juno_current_slot = 0u;")
                    .replace("${JUNO_SLICE_START_DECLARATION}", "static uint32_t juno_slice_start = 0u;")
                    .replace("${JUNO_CARRIER_DECLARATIONS}", "")
                    .replace("${JUNO_CARRIER_FILTER}", "")
                    .replace("${JUNO_PLACEMENT}", "")
                    .replace("${JUNO_CURRENT_SCAN}", "index == juno_current_slot ? marker : nullptr")
                    .replace("${JUNO_PLACE_NEW_THREAD}", "")
                    .replace("${JUNO_SET_CARRIER}", "")
                    .replace("${JUNO_SLOT_CARRIER_FIELD}", "")
                    .replace("${JUNO_SLOT_CARRIER_ACCESSOR}", "")
                    .replace("${JUNO_RUNTIME_UNLOCK}", "")
                    .replace("${JUNO_RUNTIME_RELOCK}", "")
                    .replace("${JUNO_HANDOFF}", """
                            if (finished) {
                                juno_port_exit(from, to);
                              } else {
                                juno_port_switch(from, to);
                              }""")
                    .replace("${JUNO_PICK_ENTER}", "")
                    .replace("${JUNO_BLOCK_HANDOFF}",
                            "if (next != juno_current_slot) juno_sched_handoff(next, false);")
                    .replace("${JUNO_PICK_EXIT}", "")
                    .replace("${JUNO_SLOT_REUSABLE}", "")
                    .replace("${JUNO_CARRIER_FUNCTIONS}", "")
                    .replace("${JUNO_THREAD_ADOPT}", "  JunoThreadObject* thread = juno_slots[slot].thread;")
                    .replace("${JUNO_FINISH_ENTER}", "")
                    .replace("${JUNO_FINISH_HANDOFF}", """
                              for (;;) {
                                uint32_t next = juno_sched_pick(false);
                                if (next != JUNO_NO_SLOT) {
                                  juno_sched_handoff(next, true);
                                  return;
                                }
                                ${JUNO_CORE_DELAY}(1u);
                              }""".indent(2).stripTrailing().replace("${JUNO_CORE_DELAY}", delayFunction))
                    .replace("${JUNO_START_IDLE_CARRIER}", "")
                    .replace("${JUNO_MAIN_EXIT}", """
                            extern "C" void juno_thread_main_exit() {
                              if (juno_live_threads == 0u) return;
                              juno_slots[juno_current_slot].state = JUNO_SLOT_JOINING_ALL;
                              juno_sched_block();
                            }""");
        }
    }

    record Multiple(int carrierCount) implements SchedulerCarriers {
        @Override
        public String startPreemption() {
            return counted("""
                      static bool juno_preempt_started[${JUNO_CARRIER_COUNT}] = {};
                      if (!juno_preempt_started[juno_port_carrier_id()]) {
                        juno_preempt_started[juno_port_carrier_id()] = true;
                        juno_port_preempt_start();
                      }""");
        }

        @Override
        public String apply(String template, String carrierLoad, String delayFunction) {
            // A finishing task's completion touches its scope, which a thread on the other carrier may read or change
            // at the same time, so it runs under the runtime lock.
            JavaCallbacks callbacks = new JavaCallbacks(carrierCount);
            String withCallbacks = callbacks.declarations() + callbacks.around(callbacks.around(
                    lockTaskCompletion(template), "juno_thread_entry(barrier[4]);"),
                    "int32_t configured = juno_task_configuration_entry(operatorHandle, configuration);");
            return withCallbacks.replace("${JUNO_CURRENT_SLOT_DECLARATION}", counted("""
                            static uint32_t juno_current_slots[${JUNO_CARRIER_COUNT}] = {};
                            #define juno_current_slot juno_current_slots[juno_port_carrier_id()]
                            """))
                    .replace("${JUNO_SLICE_START_DECLARATION}", counted("""
                            static uint32_t juno_slice_starts[${JUNO_CARRIER_COUNT}] = {};
                            #define juno_slice_start juno_slice_starts[juno_port_carrier_id()]
                            """))
                    .replace("${JUNO_CARRIER_DECLARATIONS}", counted("""
                            extern "C" uint32_t juno_port_carrier_id();
                            // main runs on whichever core the board runs the sketch on. The first scheduler call is
                            // always main's (no other thread exists yet): it records that core as main's carrier and
                            // leaves every other carrier idle until a thread is placed on it.
                            static bool juno_carriers_ready = false;
                            static void juno_carriers_init() {
                              if (juno_carriers_ready) return;
                              juno_carriers_ready = true;
                              uint32_t mainCarrier = juno_port_carrier_id();
                              juno_slots[0].carrier = mainCarrier;
                              for (uint32_t carrier = 0u; carrier < ${JUNO_CARRIER_COUNT}u; carrier++) {
                                juno_current_slots[carrier] = carrier == mainCarrier ? 0u : JUNO_NO_SLOT;
                              }
                            }
                            static uint32_t juno_current_carrier() {
                              juno_carriers_init();
                              return juno_port_carrier_id();
                            }
                            """))
                    .replace("${JUNO_CARRIER_FILTER}", """
                              if (slot.carrier != juno_current_carrier()) return false;
                            """)
                    .replace("${JUNO_PLACEMENT}", counted("""
                            static bool juno_carrier_empty(uint32_t carrier) {
                              for (uint32_t index = 0u; index < juno_slot_count; index++) {
                                if (juno_slots[index].state != JUNO_SLOT_FREE && juno_slots[index].carrier == carrier) {
                                  return false;
                                }
                              }
                              return true;
                            }

                            // A thread waiting for others to finish uses no CPU, so it does not count as a carrier's
                            // load: an owner that forks and then joins leaves its carrier to what it forked.
                            static bool juno_slot_waits(uint32_t index) {
                              uint32_t state = juno_slots[index].state;
                              return state == JUNO_SLOT_JOINING || state == JUNO_SLOT_JOINING_ALL
                                  || state == JUNO_SLOT_JOINING_SCOPE;
                            }

                            // Where the next thread runs, chosen before its slot: the carrier with the fewest threads
                            // that can run, and on a tie the carrier of the thread starting it, which usually joins
                            // what it starts next. A slot's task stays on the core it was created on, so only a
                            // free slot that suits the target is taken while one exists.
                            static uint32_t juno_placement_target = 0u;
                            static bool juno_placement_strict = false;

                            static bool juno_slot_suits(uint32_t slot) {
                              if (!juno_placement_strict) return true;
                              uint32_t fixed = juno_port_fixed_carrier(slot);
                              return fixed >= ${JUNO_CARRIER_COUNT}u || fixed == juno_placement_target;
                            }

                            static void juno_place_new_thread() {
                              juno_carriers_init();
                              uint32_t loads[${JUNO_CARRIER_COUNT}] = {};
                              for (uint32_t index = 0u; index < juno_slot_count; index++) {
                                if (juno_slots[index].state != JUNO_SLOT_FREE && !juno_slot_waits(index)) {
                                  loads[juno_slots[index].carrier]++;
                                }
                              }
                              uint32_t selected = juno_current_carrier();
                              for (uint32_t carrier = 0u; carrier < ${JUNO_CARRIER_COUNT}u; carrier++) {
                                if (loads[carrier] < loads[selected]) selected = carrier;
                              }
                              juno_placement_target = selected;
                              juno_placement_strict = false;
                              for (uint32_t slot = 1u; slot < juno_slot_count; slot++) {
                                if (juno_slots[slot].state != JUNO_SLOT_FREE || !juno_port_reusable(slot)) continue;
                                juno_placement_strict = true;
                                if (juno_slot_suits(slot)) return;
                                juno_placement_strict = false;
                              }
                            }

                            // The carrier of the slot just taken: its task's core once it has one, else the target.
                            static uint32_t juno_new_thread_carrier(uint32_t slot) {
                              uint32_t fixed = juno_port_fixed_carrier(slot);
                              return fixed < ${JUNO_CARRIER_COUNT}u ? fixed : juno_placement_target;
                            }
                            """))
                    .replace("${JUNO_CURRENT_SCAN}", "juno_slots[index].carrier == juno_current_carrier() "
                            + "&& index == juno_current_slot ? marker : nullptr")
                    .replace("${JUNO_PLACE_NEW_THREAD}", "  juno_place_new_thread();\n")
                    .replace("${JUNO_SET_CARRIER}", "  juno_slots[slot].carrier = juno_new_thread_carrier(slot);\n")
                    .replace("${JUNO_SLOT_CARRIER_FIELD}", "  uint32_t carrier;\n")
                    .replace("${JUNO_SLOT_CARRIER_ACCESSOR}",
                            "extern \"C\" uint32_t juno_slot_carrier(uint32_t slot) { return juno_slots[slot].carrier; }\n")
                    // A thread never parks holding the runtime lock: it gives every level up, nested ones included,
                    // and takes them all back once it runs again (#635).
                    .replace("${JUNO_RUNTIME_UNLOCK}", """
                            uint32_t juno_scheduler_depth = 0u;
                              while (juno_runtime_owned()) {
                                juno_runtime_exit();
                                juno_scheduler_depth++;
                              }
                            \s\s""")
                    .replace("${JUNO_RUNTIME_RELOCK}", """
                            while (juno_scheduler_depth > 0u) {
                                    juno_runtime_enter();
                                    juno_scheduler_depth--;
                                  }
                                  juno_runtime_exit();
                            \s\s\s\s\s\s""")
                    // Which thread a carrier runs changes only under the runtime lock, so a cancel on the other carrier
                    // comes entirely before or after it. The lock is free before that thread is woken: on some ports it
                    // belongs to the core, which both threads share.
                    .replace("${JUNO_HANDOFF}", """
                            while (juno_runtime_owned()) juno_runtime_exit();
                              juno_port_start(to);
                              if (!finished) juno_port_park(from);""")
                    .replace("${JUNO_PICK_ENTER}", "juno_runtime_enter();\n    juno_port_check_killed();\n    ")
                    .replace("${JUNO_BLOCK_HANDOFF}", """
                            if (next != juno_current_slot) {
                                    juno_sched_handoff(next, false);
                                    juno_runtime_enter();
                                    juno_port_check_killed();
                                  }""")
                    .replace("${JUNO_PICK_EXIT}", "juno_runtime_exit();\n    ")
                    .replace("${JUNO_SLOT_REUSABLE}", " || !juno_port_reusable(slot) || !juno_slot_suits(slot)")
                    .replace("${JUNO_CARRIER_FUNCTIONS}", """
                            // Loads a thread's own state into its carrier's per-carrier state.
                            static void juno_carrier_load(uint32_t slot) {${JUNO_CARRIER_LOAD_BODY}
                            }

                            // Whether the caller's carrier runs this thread now.
                            static bool juno_carrier_runs(uint32_t slot) {
                              return juno_current_slot == slot;
                            }

                            // A thread finished, or a cancelled thread's task stopped: if its carrier was running it,
                            // hand the carrier to the next runnable thread there (which may be a new thread in the same
                            // slot), or leave the carrier idle once no thread is left on it.
                            static void juno_carrier_vacate(uint32_t slot) {
                              juno_runtime_enter();
                              if (juno_current_slot != slot) {
                                juno_runtime_exit();
                                return;
                              }
                              for (;;) {
                                uint32_t next = juno_sched_pick(true);
                                if (next != JUNO_NO_SLOT) {
                                  juno_current_slot = next;
                                  juno_carrier_load(next);
                                  juno_runtime_exit();
                                  juno_port_start(next);
                                  return;
                                }
                                if (juno_carrier_empty(juno_current_carrier())) {
                                  juno_current_slot = JUNO_NO_SLOT;
                                  juno_runtime_exit();
                                  return;
                                }
                                juno_runtime_exit();
                                ${JUNO_CORE_DELAY}(1u);
                                juno_runtime_enter();
                              }
                            }

                            """)
                    // A thread cancelled before it ran has no thread object left. Marked in Java before the lock is
                    // released, the thread keeps the object: no collection starts until its next safepoint.
                    .replace("${JUNO_THREAD_ADOPT}", """
                              juno_runtime_enter();
                              juno_port_check_killed();
                              juno_carrier_load(slot);
                              JunoThreadObject* thread = juno_slots[slot].thread;
                              juno_java_resume();
                              juno_runtime_exit();""".indent(2).stripTrailing())
                    // A cancelled thread that ran to its end stops as cancelled: the cancel freed its slot already.
                    .replace("${JUNO_FINISH_ENTER}",
                            "  juno_java_pause();\n  juno_runtime_enter();\n  juno_port_check_killed();\n")
                    .replace("${JUNO_FINISH_HANDOFF}", "  juno_runtime_exit();\n  juno_carrier_vacate(slot);")
                    .replace("${JUNO_START_IDLE_CARRIER}", "\n" + """
                            // An idle carrier has no thread to hand it over: the new thread starts there at once.
                            if (juno_current_slots[juno_slots[slot].carrier] == JUNO_NO_SLOT) {
                              juno_current_slots[juno_slots[slot].carrier] = slot;
                              juno_port_start(slot);
                            }""".indent(2).stripTrailing())
                    .replace("${JUNO_MAIN_EXIT}", """
                            extern "C" void juno_thread_main_exit() {
                              juno_runtime_enter();
                              if (juno_live_threads == 0u) {
                                juno_runtime_exit();
                                return;
                              }
                              juno_slots[juno_current_slot].state = JUNO_SLOT_JOINING_ALL;
                              juno_sched_block();
                              juno_runtime_exit();
                            }
                            """)
                    .replace("${JUNO_CARRIER_LOAD_BODY}", carrierLoad)
                    .replace("${JUNO_CORE_DELAY}", delayFunction);
        }

        private static String lockTaskCompletion(String template) {
            return template.replace("juno_task_complete(thread, 0);",
                            "juno_runtime_enter();\n  juno_port_check_killed();\n  juno_task_complete(thread, 0);\n  juno_runtime_exit();")
                    .replace("juno_task_complete(thread, result);",
                            "juno_runtime_enter();\n  juno_port_check_killed();\n  juno_task_complete(thread, result);\n  juno_runtime_exit();");
        }

        private String counted(String text) {
            return text.replace("${JUNO_CARRIER_COUNT}", Integer.toString(carrierCount));
        }
    }
}
