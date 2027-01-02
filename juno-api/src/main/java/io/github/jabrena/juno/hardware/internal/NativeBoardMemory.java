package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.memory.BoardMemory;

/**
 * The board's {@link BoardMemory}: each method is an intrinsic the compiler lowers to its runtime shim, so it has no
 * Java body and cannot run, or be mocked, on a desktop JVM. Mock {@link BoardMemory} instead.
 *
 * @since 0.1.0
 */
public final class NativeBoardMemory implements BoardMemory {
    /** The board's own arena and flash figures: the only instance. */
    public static final NativeBoardMemory INSTANCE;

    /**
     * What {@link io.github.jabrena.juno.hardware.MCU#getBoardMemory()} returns: the board's figures, unless a
     * whole-program emulator in a test replaced them.
     */
    private static BoardMemory boardMemory;

    static {
        INSTANCE = new NativeBoardMemory();
        boardMemory = INSTANCE;
    }

    private NativeBoardMemory() {
    }

    /** The board memory {@link io.github.jabrena.juno.hardware.MCU#getBoardMemory()} hands out. */
    public static BoardMemory boardMemory() {
        return boardMemory;
    }

    /**
     * Makes {@link io.github.jabrena.juno.hardware.MCU#getBoardMemory()} hand out {@code replacement}: for a
     * whole-program emulator in a test, never on the board.
     */
    public static void setBoardMemory(BoardMemory replacement) {
        boardMemory = replacement;
    }

    @Override
    public native int arenaUsedBytes();

    @Override
    public native int arenaCapacityBytes();

    @Override
    public native int arenaAllocatedBytes();

    @Override
    public native int arenaLiveBytes();

    @Override
    public native int flashUsedBytes();

    @Override
    public native int flashCapacityBytes();

    @Override
    public native int externalCapacityBytes();

    @Override
    public native int externalFreeBytes();

    @Override
    public native int externalLargestFreeBlockBytes();

    @Override
    public native int internalFreeBytes();

    @Override
    public native int internalLargestFreeBlockBytes();
}
