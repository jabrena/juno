package io.github.jabrena.juno.hardware;

import org.jspecify.annotations.Nullable;

/**
 * Explicit access to the board's external memory, such as PSRAM on ESP32 boards or SDRAM on the Portenta H7.
 *
 * <p>External memory is an off-heap byte store. A successful {@link #allocate(int)} returns a positive opaque handle,
 * not a native address and not a Java object. The caller owns the handle and must call {@link #release(int)} exactly once
 * when the payload is no longer needed. The garbage collector does not scan or reclaim the payload.
 *
 * <p>Buffers are zero-initialized, at least four-byte aligned and byte-addressable. Generic buffers are CPU-accessible
 * only; they are not an implicit DMA or interrupt-safe allocation. On dual-core ESP32 boards Juno serializes each
 * intrinsic call across carriers, including registry mutation and payload copies; callers still need higher-level
 * synchronization when several calls form one logical transaction. The runtime never falls back to internal SRAM.
 *
 * <p>{@link #newByteArray(int)}, {@link #newShortArray(int)} and {@link #newIntArray(int)} instead return ordinary
 * Java arrays whose elements live in external memory, for large tables a program indexes directly.
 */
public final class ExternalMemory {

    /** Successful scalar mutation or release. Successful bulk operations return their byte count instead. */
    public static final int OK = 0;

    /** The requested size, value, or array range is invalid. */
    public static final int ERROR_INVALID_ARGUMENT = -1;

    /** No usable external memory was detected by the runtime. */
    public static final int ERROR_UNAVAILABLE = -2;

    /** The request cannot fit in the current largest external-memory block. */
    public static final int ERROR_EXHAUSTED = -3;

    /** The handle is unknown, released, forged or stale. */
    public static final int ERROR_INVALID_HANDLE = -4;

    /** The requested external-memory range does not fit the buffer. */
    public static final int ERROR_OUT_OF_BOUNDS = -5;

    /** The fixed registry has no free live-handle slot or token space. */
    public static final int ERROR_HANDLE_LIMIT = -6;

    /** Maximum number of simultaneously live generic external-memory handles. */
    public static final int MAX_LIVE_HANDLES = 16;

    private ExternalMemory() {
    }

    /** Whether the runtime currently exposes usable external memory. */
    public static native boolean isAvailable();

    /** The board's nominal external-memory capacity, or zero for an unsupported runtime. */
    public static native int nominalCapacityBytes();

    /** Total external memory detected by the runtime allocator, independent of current free space. */
    public static native int totalBytes();

    /** Current free external-memory bytes; fragmentation can make the largest request smaller. */
    public static native int freeBytes();

    /** Largest currently allocatable contiguous external-memory block. */
    public static native int largestFreeBlockBytes();

    /**
     * Allocates a zero-initialized caller-owned external-memory buffer.
     *
     * @param byteCount positive number of bytes
     * @return a positive opaque handle, or a negative {@code ERROR_*} result
     */
    public static native int allocate(int byteCount);

    /**
     * Returns a live buffer's capacity.
     *
     * @param handle an opaque handle returned by {@link #allocate(int)}
     * @return the capacity in bytes, or {@link #ERROR_INVALID_HANDLE}
     */
    public static native int capacity(int handle);

    /** Reads one unsigned byte. */
    public static native int readByte(int handle, int offset);

    /** Writes one byte. The value must be in {@code 0..255}. */
    public static native int writeByte(int handle, int offset, int value);

    /** Copies bytes from external memory into a caller-owned Java array. */
    public static int read(int handle, int sourceOffset, byte[] destination, int destinationOffset, int length) {
        return read(handle, sourceOffset, destination, destination.length, destinationOffset, length);
    }

    /** Copies bytes from a caller-owned Java array into external memory. */
    public static int write(int handle, int destinationOffset, byte[] source, int sourceOffset, int length) {
        return write(handle, destinationOffset, source, source.length, sourceOffset, length);
    }

    /** Native overload carrying the Java array capacity for complete bounds validation. */
    static native int read(int handle, int sourceOffset, byte[] destination, int destinationCapacity,
                           int destinationOffset, int length);

    /** Native overload carrying the Java array capacity for complete bounds validation. */
    static native int write(int handle, int destinationOffset, byte[] source, int sourceCapacity, int sourceOffset,
                            int length);

    /** Releases a live buffer exactly once. */
    public static native int release(int handle);

    /**
     * Allocates a zero-filled {@code byte[]} whose elements live in external memory.
     *
     * <p>The result is an ordinary Java array: {@code array[i]} and {@code array.length} work as usual, with the same
     * bounds checks, and it can be passed wherever a {@code byte[]} is accepted. Use it for large tables a program
     * allocates once at startup and keeps for its whole run, such as map or model data that does not fit the arena.
     *
     * <p>The array is pinned: the garbage collector never moves, scans or reclaims it, and there is no way to free it.
     * It does not use a handle, so it does not count against {@link #MAX_LIVE_HANDLES}. Elements are read through the
     * external-memory cache, so random access is slower than in internal SRAM. Do not hand the array to a peripheral
     * that reads memory by DMA. Not available on the AI Thinker ESP32-CAM.
     *
     * @param length number of elements, zero or more
     * @return the array, or {@code null} when {@code length} is negative or the external memory has no block that
     *     large; the runtime never falls back to internal SRAM
     */
    public static native byte @Nullable [] newByteArray(int length);

    /**
     * Allocates a zero-filled {@code short[]} whose elements live in external memory; the rules of
     * {@link #newByteArray(int)} apply.
     *
     * @param length number of elements, zero or more
     * @return the array, or {@code null} when {@code length} is negative or the request does not fit
     */
    public static native short @Nullable [] newShortArray(int length);

    /**
     * Allocates a zero-filled {@code int[]} whose elements live in external memory; the rules of
     * {@link #newByteArray(int)} apply.
     *
     * @param length number of elements, zero or more
     * @return the array, or {@code null} when {@code length} is negative or the request does not fit
     */
    public static native int @Nullable [] newIntArray(int length);
}
