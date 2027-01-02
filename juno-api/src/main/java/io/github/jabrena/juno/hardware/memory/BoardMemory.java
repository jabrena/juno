package io.github.jabrena.juno.hardware.memory;

/**
 * Read-only introspection into Juno's arena allocator, the program's flash footprint and the board's external memory.
 * {@link io.github.jabrena.juno.hardware.MCU#getBoardMemory()} is the board's own answer, which the compiler lowers to its runtime shim; a unit test
 * passes {@code mock(BoardMemory.class)} instead. The arena figures are useful for a health-check heartbeat over
 * {@link io.github.jabrena.juno.hardware.serial.Serial}: a value that keeps climbing and never comes back down across
 * many collection cycles indicates something is holding references it shouldn't (an unintended leak), whereas one
 * that rises and falls as requests are served and reclaimed is healthy.
 *
 * @since 0.3.0
 */
public interface BoardMemory {

    /** Bytes currently allocated in Juno's arena (never negative, capped at the arena's fixed capacity). */
    int arenaUsedBytes();

    /**
     * The arena's total size in bytes, fixed when the program is compiled (the Maven plugin's {@code juno.Xmx}).
     * Subtract {@link #arenaUsedBytes()} to tell whether a large allocation fits before making it.
     */
    int arenaCapacityBytes();

    /**
     * Bytes handed out by every allocation since the program started, block headers included; it wraps around past
     * {@code Integer.MAX_VALUE}, so compare two readings by subtracting them. Unlike {@link #arenaUsedBytes()}, which
     * stays put while freed blocks are reused, it grows with every allocation, so a section of code whose readings
     * before and after are equal allocated nothing at all.
     */
    int arenaAllocatedBytes();

    /**
     * Runs a garbage collection now and returns the bytes the surviving objects hold, block headers included. Taken at
     * the same point of a repeated cycle (after each client disconnects, for one), a value that returns to the same
     * baseline shows the cycle leaks nothing; one that keeps climbing is a leak. The collector is conservative, so a
     * stale word on a stack can keep a dead object alive for one reading. A collection pauses the program, so call it
     * for measurements, not in a fast loop.
     */
    int arenaLiveBytes();

    /**
     * Bytes of program flash the running image occupies: code, constants and the initial values of static data.
     */
    int flashUsedBytes();

    /** Bytes of program flash available to a program on this board, the limit {@link #flashUsedBytes()} counts toward. */
    int flashCapacityBytes();

    /**
     * Bytes of external memory (PSRAM on ESP32 boards, SDRAM on the Portenta H7) the runtime detected, independent of
     * current free space; zero on a board without external memory, so {@code externalCapacityBytes() > 0} tells
     * whether {@link ExternalMemory} can allocate at all.
     */
    int externalCapacityBytes();

    /** External-memory bytes still free; fragmentation can make the largest request smaller. Zero without one. */
    int externalFreeBytes();

    /** The largest contiguous external-memory block {@link ExternalMemory} can allocate now. Zero without one. */
    int externalLargestFreeBlockBytes();

    /**
     * Bytes still free in the chip's internal memory outside Juno's arena, which the board's Wi-Fi, sockets and TLS
     * library allocate from. Reported on the ESP32 boards; zero on the others, whose cores do not tell.
     */
    int internalFreeBytes();

    /**
     * The largest contiguous block of that internal memory. A native allocation can fail with plenty of bytes free when
     * this is small. Zero where {@link #internalFreeBytes()} is not reported.
     */
    int internalLargestFreeBlockBytes();
}
