package io.github.jabrena.juno.lowering;

import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.DatagramMethods;
import io.github.jabrena.juno.intrinsic.RandomAccessFileMethods;
import io.github.jabrena.juno.intrinsic.SocketMethods;
import io.github.jabrena.juno.linker.BigNumberSupport;
import io.github.jabrena.juno.linker.ConcurrencySupport;
import io.github.jabrena.juno.linker.DatagramSupport;
import io.github.jabrena.juno.linker.ScopedValueSupport;
import io.github.jabrena.juno.linker.SocketSupport;
import io.github.jabrena.juno.linker.StructuredTaskSupport;
import io.github.jabrena.juno.linker.UuidSupport;

import java.util.List;

/**
 * The built-in exceptions the runtime itself raises on behalf of a JDK class, never through a {@code new} in the
 * program: a program calling into that class needs their class ids even if it never names them.
 *
 * @since 0.1.0
 */
final class RuntimeRaisedExceptions {
    private final RandomAccessFileMethods randomAccessFileMethods = new RandomAccessFileMethods();

    private final ScopedValueSupport scopedValueSupport = new ScopedValueSupport();

    private final BigNumberSupport bigNumberSupport = new BigNumberSupport();

    private final UuidSupport uuidSupport = new UuidSupport();
    private final DatagramSupport datagramSupport = new DatagramSupport();
    private final SocketSupport socketSupport = new SocketSupport();

    private final StructuredTaskSupport structuredTaskSupport = new StructuredTaskSupport();

    private final ConcurrencySupport concurrencySupport = new ConcurrencySupport();

    /** The exceptions the runtime may raise while running a method of {@code owner}. */
    List<String> raisedBy(MethodRef called) {
        String owner = called.owner();
        if (owner.equals("io/github/jabrena/juno/hardware/internal/NativeGpio")
                && (called.name().equals("digitalPin") || called.name().equals("analogPin"))) {
            return List.of("java/lang/IllegalArgumentException");
        }
        if (owner.equals("java/util/concurrent/CyclicBarrier")) {
            return List.of("java/lang/InterruptedException", "java/util/concurrent/BrokenBarrierException");
        }
        if (owner.equals("java/lang/Thread") || owner.equals("java/lang/Object")
                || owner.equals("java/util/concurrent/locks/ReentrantLock")
                || concurrencySupport.isConcurrencyClass(owner)) {
            return List.of("java/lang/InterruptedException");
        }
        if (structuredTaskSupport.isStructuredTaskOwner(owner)) {
            return List.of("java/lang/IllegalStateException", "java/util/concurrent/ExecutionException");
        }
        if (scopedValueSupport.isScopedValueOwner(owner)) {
            return List.of("java/util/NoSuchElementException");
        }
        if (bigNumberSupport.isBigNumberOwner(owner)) {
            return List.of(ExceptionRouting.ARITHMETIC_EXCEPTION, "java/lang/NumberFormatException",
                    "java/lang/IllegalArgumentException");
        }
        if (socketSupport.isSocketOwner(owner)) {
            return SocketMethods.EXCEPTIONS;
        }
        if (datagramSupport.isDatagramOwner(owner)) {
            return DatagramMethods.EXCEPTIONS;
        }
        if (uuidSupport.isUuidOwner(owner)) {
            return List.of("java/lang/IllegalArgumentException");
        }
        if (randomAccessFileMethods.isOwner(owner)) {
            return RandomAccessFileMethods.EXCEPTIONS;
        }
        return List.of();
    }
}
