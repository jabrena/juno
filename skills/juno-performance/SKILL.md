---
name: juno-performance
description: Use when a Juno program is correct but too slow on the board — a low frame rate, a loop or frame that takes too long, a pause, or a program that slows down as it runs or on bigger inputs. Gives the loop of measuring on the board first (phase timers over juno:monitor, the GC log), finding the hot code on the JVM with Java Flight Recorder over the same Java, fixing the cost without changing behavior (and proving it with deterministic runs), and measuring on the board again; with what JFR results do and do not carry over to compiled code, and the costs that are typical on these boards. Triggers include low fps, slow frame, program gets slower, profile a Juno program, JFR, hot method, optimize for the board.
---
# Making a Juno program faster

A slow program passes every layer of the `juno-debugging` triage: it compiles, links and prints the right thing,
only too late. Work in this order, and do not skip the first step: the board decides what is slow, the JVM only
helps find where.

1. **Measure on the board**: split the slow loop into phases and time each one.
2. **Find the hot code on the JVM** with Java Flight Recorder over the same Java.
3. **Change the cost, not the behavior**, and prove it with deterministic runs.
4. **Measure on the board again** with the same timers.

## 1. Measure on the board

- **Time phases with the board's clock.** Take `Clock.micros()` at the start of each phase of the loop (input,
  logic, drawing, sending to the display, network) and accumulate the differences. Every N iterations print the
  averages over serial, with whatever state explains them (position, counts of active objects, the input size), and
  reset the sums. Printing on every iteration costs more than most phases: aggregate, then print.
- **Keep the timers in the program behind a `static final boolean`.** With it `false` the printing code is not
  linked, so it costs no flash or RAM on boards that are short of both; the additions themselves are negligible.
- **Capture the serial port** with the Maven plugin, long enough to reach the slow part:
  `sleep 600 | script -q perf.log ./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=<id> -Djuno.port=<port>`.
  Watch how each phase grows over time or between inputs: a phase that grows with the run (objects created,
  entities that changed state) points at different code than one that grows with the input (a bigger map, more
  data).
- **Rule out the collector** with `-Djuno.gcLog=true`: every collection prints `[juno-gc] collect: used A -> B`. No
  collection during the slow part means the GC is not the cost; collections there mean allocation in the loop (see
  the `juno-zero-allocation` skill). A periodic print of `BoardMemory.arenaUsedBytes()` shows whether the loop
  allocates at all.
- **A phase that stays slow while it has nothing to show** (no pixels sent, no packets) is computation, not I/O.

## 2. Find the hot code on the JVM with Java Flight Recorder

Juno programs are plain Java, so the same code runs on the JVM, headless, with the test classpath's doubles in place
of the board: `SimulatedClock`, `Serial`, `Random`, `Delay` and the emulated devices under `juno-examples/src/test`
(`EmulatedBoardExtension` and friends). Drive the slow part from a test, then record it:

```bash
./mvnw -o -f juno-examples/pom.xml test-compile
./mvnw -o -f juno-examples/pom.xml surefire:test -Dtest=<SlowPartTest> -Dsurefire.failIfNoSpecifiedTests=false \
  "-DargLine=-XX:StartFlightRecording=filename=/tmp/slow.jfr,settings=profile"
jfr view hot-methods /tmp/slow.jfr
jfr print --events jdk.ExecutionSample --stack-depth 64 /tmp/slow.jfr > samples.txt
```

`hot-methods` gives the self time. For the inclusive picture, aggregate `samples.txt` by the program's own frames:
count, per method, the samples whose stack contains it. The chain from the loop down to the leaf (which caller
makes the expensive call, and how often) is what to fix, more than the leaf itself.

**What carries over to the board and what does not:**

- **Carries over**: algorithmic cost. Work that scales with the number of objects times the size of the data, scans
  of a whole table where a few entries matter, the same expensive query repeated per item or per frame.
- **Does not**: absolute times and close calls between two small costs. The JIT inlines, vectorizes and caches in
  ways compiled Thumb-2, Xtensa or AVR code does not; float, `Math.sqrt`, trigonometry, interface dispatch and memory
  access cost very differently there. Trust the JVM for *where*; trust only the board for *how much*.
- **Not on the JVM at all**: display and bus transfers, radio and network waits, serial output. Those are measured
  in step 1 only.

## 3. Change the cost, not the behavior

- **Prefer removing work over making it faster**: an index instead of a scan (a grid or a per-cell list for
  spatial queries, a precomputed table for repeated lookups), doing a check every N iterations staggered by index
  (`((frame + i) & 31) == 0`) for things that do not need every frame, cheap rejects before expensive tests.
- **Keep results identical.** An index or a reordering must return exactly what the scan did: when several
  candidates tie, break the tie by a stable key (the lower index), not by visiting order, or the program takes
  another path from then on.
- **Prove it with deterministic runs.** Seed the run (the doubles' `Random` takes a fixed seed), play the same inputs
  with the old path and the new one, and compare every outcome you can observe: end state, counts, frames. While
  developing, run both paths side by side and report the first query where they disagree; delete that probe after.
- **Compare fresh runs.** Static state survives between two runs in the same JVM (a clock that kept advancing, a
  seed taken from it, caches): compare the first run of each configuration, or one JVM per configuration.
- **Mind the arena.** An index costs RAM in the fixed arena: size it for the largest input, allocate it once at
  startup with the other tables, and raise `-Djuno.Xmx` only as far as the board's link and the `Arena:` line of
  the build allow. Re-read `JUNO-RISK-002` after the change.

## 4. Measure on the board again

Flash with the same timers, capture the same part, and compare phase by phase with step 1. Report before and after
per phase and the resulting rate; when a loop has a fixed period, say so (a rate at that period is the ceiling, not a
measurement of the work). Then switch the timers off again.

## Costs typical on these boards

- **Scans per iteration**: a loop over every element inside a loop over every active object grows with both; it is
  the first thing to look for when a program slows down on larger inputs or as more objects become active.
- **Floating point**: the UNO R4's Cortex-M4 and the ESP32-S3 have single-precision FPUs only, so `double` math is
  done in software there; the Portenta's Cortex-M7 has a double-precision FPU, and AVR has none.
- **`System.arraycopy`**: lowered to a word copy, it is only correct for `int[]`; copy other primitive arrays in a
  loop.
- **Allocation in the loop**: costs collections at unpredictable moments (see `juno-zero-allocation`).
- **Serial output**: each print blocks for its bytes at the configured baud rate; print aggregates, not per
  iteration.
- **Display transfers**: the bytes sent per frame, and how many address windows they take, decide the drawing
  phase; send only what changed.
