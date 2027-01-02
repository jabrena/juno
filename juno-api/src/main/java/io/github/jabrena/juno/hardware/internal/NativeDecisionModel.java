package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;

/**
 * The board's {@link DecisionModelRuntime}: compiler intrinsics for the native JDM1 evaluator, which reads either the
 * table the build linked into flash or an external-memory copy of an SD-card file in place, and
 * {@link ExternalMemory} for that copy.
 *
 * @since 0.1.0
 */
public final class NativeDecisionModel implements DecisionModelRuntime {
    private static final DecisionModel INSTANCE = new JdmDecisionModel(new NativeDecisionModel());

    private NativeDecisionModel() {
    }

    /** The selected board's shared decision-model engine. */
    public static DecisionModel decisionModel() {
        return INSTANCE;
    }

    @Override
    public native int beginLinked();

    @Override
    public native int beginExternalMemory(int handle, int size);

    @Override
    public native int actionCount();

    @Override
    public native int featureCount();

    /** Runs the loaded JDM1 model over caller-owned buffers. */
    @Override
    public native int evaluate(int[] state, int[] legalActions);

    @Override
    public native void unload();

    @Override
    public int allocate(int bytes) {
        return ExternalMemory.allocate(bytes);
    }

    @Override
    public int write(int handle, int offset, byte[] source, int length) {
        return ExternalMemory.write(handle, offset, source, 0, length);
    }

    @Override
    public void free(int handle) {
        ExternalMemory.release(handle);
    }
}
