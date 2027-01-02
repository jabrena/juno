package io.github.jabrena.juno.backend.runtime;

import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;

import java.util.Set;

/**
 * Hardware calls that wait without holding up the other threads. The runtime is never preempted part-way, so a
 * library loop that waits on a device ({@code delay(1)} until a response arrives) used to stall every thread for as
 * long as it waited. Such loops call {@code juno_io_wait} instead: with threads it sleeps the calling thread, so the
 * others run meanwhile; without threads it is the plain {@code delay} it replaced.
 *
 * <p>A thread that sleeps inside a library call can find another thread entering the same library, which none of the
 * Arduino libraries tolerate halfway through a transaction. So each waiting entry point holds a device guard
 * ({@code JunoIoGuard}) for its whole call: a second thread waits its turn, like a {@code synchronized} method, while
 * threads that do not touch the device keep running. HTTP requests instead use core-bounded, independently owned
 * {@code JunoHttpGuard} leases: two on the R4, whose blocking TLS handshake can starve another response. Wi-Fi setup and the HTTP server retain the exclusive network guard. A guard records its owner; cancelling a structured subtask that
 * owns one runs the guard's abort hook (closing a half-used client) and releases it, so the device does not stay
 * locked by a thread that will never run again.
 *
 * <p>Some waits happen inside a vendor library, out of the shim's reach: such a call still holds every thread.
 *
 * @since 0.1.0
 */
public final class IoRuntime {
    private static final String WAIT = """
            static void juno_io_wait(uint32_t millisToWait) {
              juno_thread_sleep(static_cast<int64_t>(millisToWait));
            }
            """;

    private static final String LOCKED_WAIT = """
            static void juno_io_wait(uint32_t millisToWait) {
              bool runtimeHeld = juno_runtime_owned();
              if (runtimeHeld) juno_runtime_exit();
              juno_thread_sleep(static_cast<int64_t>(millisToWait));
              if (runtimeHeld) juno_runtime_enter();
            }
            """;

    private static final String IO_GUARD = """

            struct JunoIoGuard {
              uint32_t device;
              JunoIoGuard(uint32_t guarded, void* handle = nullptr, void (*abort)(void*) = nullptr)
                  : device(guarded) {
                juno_io_acquire(guarded, handle, abort);
              }
              ~JunoIoGuard() {
                juno_io_release(device);
              }
            };
            """;

    private static final String LOCKED_IO_GUARD = """

            struct JunoIoGuard {
              uint32_t device;
              bool runtimeReleased;
              JunoIoGuard(uint32_t guarded, void* handle = nullptr, void (*abort)(void*) = nullptr)
                  : device(guarded), runtimeReleased(juno_runtime_owned()) {
                if (runtimeReleased) juno_runtime_exit();
                juno_io_acquire(guarded, handle, abort);
                if (runtimeReleased) juno_runtime_enter();
              }
              ~JunoIoGuard() {
                if (runtimeReleased) juno_runtime_exit();
                juno_io_release(device);
                if (runtimeReleased) juno_runtime_enter();
              }
            };
            """;

    private static final String NATIVE_CALLS = """

            // A blocking library call bracketed by these runs outside the runtime: the other threads run meanwhile.
            struct JunoNativeCall {
              bool released;
              volatile uint32_t* returned;
              void* handle;
            };
            static bool juno_native_leave(JunoNativeCall& call);
            static void juno_native_return(JunoNativeCall& call);
            """;

    private static final String NO_NATIVE_CALLS = """

            // This port keeps the runtime through a blocking library call.
            struct JunoNativeCall {
              bool released;
            };
            static bool juno_native_leave(JunoNativeCall& call) {
              call.released = false;
              return false;
            }
            static void juno_native_return(JunoNativeCall&) {
            }
            """;

    private static final String LOCK_RELEASING_NATIVE_CALLS = """

            // A blocking library call bracketed by these gives the runtime lock up until it returns: the carriers
            // already run Java at the same time, so the other one keeps running instead of stalling at its next
            // runtime call. This carrier stays outside Java meanwhile, so a collection scans its stack without it.
            struct JunoNativeCall {
              bool released;
              uint32_t depth;
            };
            static bool juno_native_leave(JunoNativeCall& call) {
              call.depth = 0u;
              while (juno_runtime_owned()) {
                juno_runtime_exit();
                call.depth++;
              }
              call.released = call.depth != 0u;
              return call.released;
            }
            static void juno_native_return(JunoNativeCall& call) {
              while (call.depth > 0u) {
                juno_runtime_enter();
                call.depth--;
              }
            }
            """;

    private final RuntimeSource runtimeSource = new RuntimeSource();


    /** Whether the program reaches a library with waiting entry points, so the shim needs {@link #prelude}. */
    boolean needed(Set<ShimFeature> features) {
        return features.contains(ShimFeature.HTTP) || features.contains(ShimFeature.HTTPS)
                || features.contains(ShimFeature.HTTP_SERVER) || features.contains(ShimFeature.SD)
                || features.contains(ShimFeature.BLUETOOTH_LE)
                || features.contains(ShimFeature.BLUETOOTH_HID_HOST);
    }

    /** {@link #prelude} for a single carrier when the program needs it, else nothing. */
    String preludeFor(Set<ShimFeature> features) {
        return preludeFor(features, 1);
    }

    /**
     * {@link #prelude} when the program needs it, else nothing. Only with threads on more than one carrier do the
     * waits and guards release the runtime lock, which single-carrier ports do not define.
     */
    String preludeFor(Set<ShimFeature> features, int carrierCount) {
        return preludeFor(features, carrierCount, false);
    }

    /**
     * {@link #preludeFor(Set, int)}, with {@code nativeCalls} when a blocking library call may leave the runtime
     * ({@code juno_native_leave}); otherwise those calls are stubs that keep the runtime.
     */
    String preludeFor(Set<ShimFeature> features, int carrierCount, boolean nativeCalls) {
        return preludeFor(features, carrierCount, nativeCalls, false);
    }

    /**
     * {@link #preludeFor(Set, int, boolean)}, where {@code lockReleasingCalls} makes a blocking library call on a
     * multi-carrier port give the runtime lock up until it returns, in place of the stubs that keep it.
     */
    String preludeFor(Set<ShimFeature> features, int carrierCount, boolean nativeCalls, boolean lockReleasingCalls) {
        boolean threads = features.contains(ShimFeature.THREADS);
        boolean runtimeLock = threads && carrierCount > 1;
        return needed(features)
                ? prelude(threads, runtimeLock, threads && nativeCalls, runtimeLock && lockReleasingCalls)
                : "";
    }

    /**
     * The devices, the wait, the guard and {@code juno_io_offload}, emitted ahead of the libraries that use them.
     * {@code juno_io_offload(job, argument)} runs a device call right here. A job may wait ({@code juno_io_wait}) and
     * take guards, but never touches the arena.
     *
     * @param runtimeLock whether threads run on several carriers, so a wait or guard releases the runtime lock
     */
    String prelude(boolean threads, boolean runtimeLock) {
        return prelude(threads, runtimeLock, false);
    }

    /**
     * {@link #prelude(boolean, boolean)} plus the native-call token: a blocking library call is bracketed by
     * {@code juno_native_leave(call)} and {@code juno_native_return(call)}, which let the other threads run in between
     * when {@code nativeCalls}, and do nothing otherwise.
     */
    String prelude(boolean threads, boolean runtimeLock, boolean nativeCalls) {
        return prelude(threads, runtimeLock, nativeCalls, false);
    }

    /**
     * {@link #prelude(boolean, boolean, boolean)}, where {@code lockReleasingCalls} (with {@code runtimeLock}) brackets
     * a blocking library call by giving the runtime lock up and taking it back at the same depth.
     */
    String prelude(boolean threads, boolean runtimeLock, boolean nativeCalls, boolean lockReleasingCalls) {
        String offload = """
                static void juno_io_offload(void (*job)(void*), void* argument) {
                  job(argument);
                }
                """;
        String lockDeclarations = runtimeLock ? """
                extern "C" bool juno_runtime_owned();
                extern "C" void juno_runtime_enter();
                extern "C" void juno_runtime_exit();
                """ : "";
        String implementation = threads ? lockDeclarations + """
                extern "C" void juno_thread_sleep(int64_t millis);
                extern "C" void juno_io_acquire(uint32_t device, void* handle, void (*abort)(void*));
                extern "C" void juno_io_release(uint32_t device);
                extern "C" uint32_t juno_http_acquire(void* handle, void (*abort)(void*));
                extern "C" void juno_http_release(uint32_t device);
                """ + offload + """

                """ + (runtimeLock ? LOCKED_WAIT : WAIT) : offload + """
                static void juno_io_wait(uint32_t millisToWait) {
                  delay(millisToWait);
                }

                static void juno_io_acquire(uint32_t, void*, void (*)(void*)) {
                }

                static void juno_io_release(uint32_t) {
                }

                static uint32_t juno_http_acquire(void*, void (*)(void*)) {
                  return 0u;
                }

                static void juno_http_release(uint32_t) {
                }

                extern "C" uint32_t juno_http_server_current_device() {
                  return 0u;
                }

                extern "C" void juno_http_server_set_current_device(uint32_t) {
                }
                """;
        return """

                // ---- Juno I/O: waits that let the other threads run, bounded HTTP and one thread per other device ----
                // The HTTP leases come last: the core decides how many requests may be in flight at once.
                enum : uint32_t {
                  JUNO_IO_NETWORK,
                  JUNO_IO_STORAGE,
                  JUNO_IO_BLE,
                  JUNO_IO_HTTP_FIRST
                };

                """ + implementation + (runtimeLock ? LOCKED_IO_GUARD : IO_GUARD) + (nativeCalls ? NATIVE_CALLS
                        : lockReleasingCalls ? LOCK_RELEASING_NATIVE_CALLS : NO_NATIVE_CALLS) + """

                struct JunoHttpGuard {
                  uint32_t device;
                  JunoHttpGuard(void* handle = nullptr, void (*abort)(void*) = nullptr)
                      : device(juno_http_acquire(handle, abort)) {
                  }
                  ~JunoHttpGuard() {
                    juno_http_release(device);
                  }
                };
                """;
    }

    /**
     * The scheduler's half: who owns each device. A guard is reentrant for its owner (one guarded entry point may call
     * another), and a contender sleeps a millisecond at a time until the device is free.
     */
    String owners(int maxHttpRequests) {
        return runtimeSource.load("common/io-owners.cpp")
                .replace("${JUNO_HTTP_MAX_IN_FLIGHT}", Integer.toString(maxHttpRequests));
    }
}
