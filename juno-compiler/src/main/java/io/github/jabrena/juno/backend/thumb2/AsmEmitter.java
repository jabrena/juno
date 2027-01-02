package io.github.jabrena.juno.backend.thumb2;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.ir.JunoType;
import io.github.jabrena.juno.ir.Value;

import java.util.List;
import java.util.Map;

/**
 * The instruction-level building blocks every lowering shares: moving words between registers and a
 * method's fixed stack slots (see {@link FrameLayout}), materializing immediates and string-literal
 * addresses, calling {@code extern "C"} runtime-shim functions under AAPCS, and minting unique local
 * labels. Registers are only ever scratch within one instruction's codegen.
 *
 * @since 0.1.0
 */
public final class AsmEmitter {
    public static final int WORD = FrameLayout.WORD;
    /** Stack argument words a native-call dispatcher copies to another core (see the Portenta H7 dual-carrier port). */
    static final int DISPATCHED_STACK_WORDS = 16;
    /** Bytes {@code push {r4-r11, lr}} reserves — every prologue/epilogue is built around this. */
    static final int PUSH_BYTES = FrameLayout.PUSH_BYTES;

    private final Map<String, String> stringLiteralSymbols;
    private int labelCounter;

    AsmEmitter(Map<String, String> stringLiteralSymbols) {
        this.stringLiteralSymbols = stringLiteralSymbols;
    }

    /** A fresh assembler-local label, unique across the whole generated file. */
    String newLabel(String prefix) {
        return prefix + labelCounter++;
    }

    /** Loads the address of {@code literal}'s {@code .rodata} symbol (see {@link ProgramLayout}). */
    void emitStringAddress(StringBuilder output, String register, String literal) {
        output.append("    ldr ").append(register).append(", =")
                .append(stringLiteralSymbols.get(literal)).append('\n');
    }

    /** {@code movw}/{@code movt} loads any 32-bit bit pattern; {@code movs} is just a shorter encoding. */
    void emitLoadImmediate(StringBuilder output, String register, int value) {
        if (value >= 0 && value <= 255) {
            output.append("    movs ").append(register).append(", #").append(value).append('\n');
            return;
        }
        int low16 = value & 0xFFFF;
        int high16 = (value >>> 16) & 0xFFFF;
        output.append("    movw ").append(register).append(", #").append(low16).append('\n');
        if (high16 != 0) {
            output.append("    movt ").append(register).append(", #").append(high16).append('\n');
        }
    }

    void load(StringBuilder output, FrameLayout frame, String register, Value value) {
        Integer constant = frame.constant(value);
        if (constant != null) {
            emitLoadImmediate(output, register, constant);
        } else {
            emitLoad(output, register, frame.valueOffset(value));
        }
    }

    void store(StringBuilder output, FrameLayout frame, String register, Value value) {
        emitStore(output, register, frame.valueOffset(value));
    }

    /**
     * Whether {@code value} is a Thumb-2 modified immediate (ThumbExpandImm): an 8-bit value, the byte repeated in a
     * halfword or word pattern, or an 8-bit value with its top bit set rotated anywhere. Such a constant can be the
     * second operand of {@code cmp}, {@code and}, {@code orr}, {@code eor}, {@code add} and {@code sub} directly.
     */
    boolean isModifiedImmediate(int value) {
        int low = value & 0xFF;
        if ((value & ~0xFF) == 0
                || value == (low | low << 16)
                || value == (low << 8 | low << 24)
                || value == (low | low << 8 | low << 16 | low << 24)) {
            return true;
        }
        for (int rotation = 8; rotation < 32; rotation++) {
            int unrotated = Integer.rotateLeft(value, rotation);
            if ((unrotated & ~0xFF) == 0 && (unrotated & 0x80) != 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Loads/stores an 8-byte {@link JunoType#INT64}/{@link JunoType#FLOAT64} value as two consecutive
     * words (low word first, at the lower offset/address — matching AAPCS's own 64-bit register-pair
     * convention and real little-endian {@code int64_t}/{@code double} memory layout, so these slots'
     * bytes are bit-identical to what a real C++ variable of the same value would hold).
     */
    void load64(StringBuilder output, FrameLayout frame, String lowRegister, String highRegister, Value value) {
        emitLoad(output, lowRegister, frame.valueOffset(value));
        emitLoad(output, highRegister, frame.valueOffset(value) + WORD);
    }

    void store64(StringBuilder output, FrameLayout frame, String lowRegister, String highRegister, Value value) {
        emitStore(output, lowRegister, frame.valueOffset(value));
        emitStore(output, highRegister, frame.valueOffset(value) + WORD);
    }

    private void loadValue(StringBuilder output, FrameLayout frame, Value value, String register, int extraSpOffset) {
        Integer constant = frame.constant(value);
        if (constant != null) {
            emitLoadImmediate(output, register, constant);
        } else {
            emitLoad(output, register, frame.valueOffset(value) + extraSpOffset);
        }
    }

    void loadWord(StringBuilder output, FrameLayout frame, WordSource source, String register, int extraSpOffset) {
        switch (source) {
            case WordSource.FromValue from -> loadValue(output, frame, from.value(), register, extraSpOffset);
            case WordSource.FloatBits from -> loadValue(output, frame, from.value(), register, extraSpOffset);
            case WordSource.FromValueLow from -> emitLoad(output, register, frame.valueOffset(from.value()) + extraSpOffset);
            case WordSource.FromValueHigh from ->
                    emitLoad(output, register, frame.valueOffset(from.value()) + WORD + extraSpOffset);
            case WordSource.StringAddress address -> emitStringAddress(output, register, address.literal());
            case WordSource.Immediate immediate -> emitLoadImmediate(output, register, immediate.value());
            case WordSource.Padding ignored -> emitLoadImmediate(output, register, 0);
        }
    }

    /**
     * Calls an {@code extern "C"} runtime-shim function taking exactly {@code words.size()} plain
     * 32-bit AAPCS argument words (register args 0-3, any beyond that on a transient stack area) —
     * the same overflow-to-stack mechanism as {@link Thumb2AsmBackend}'s calls between generated
     * methods, generalized to sources that aren't necessarily a single whole {@link Value} (a wide
     * {@code long}/{@code double} argument supplies two of these, one low-word source and one
     * high-word source).
     */
    void emitShimCall(StringBuilder output, FrameLayout frame, String functionName, List<WordSource> words) {
        emitShimCall(output, frame, words, "    bl " + functionName + "\n");
    }

    /**
     * A shim call made through {@code dispatcher}: the arguments as for a direct call, the function's address in
     * {@code r12} (scratch at every call), and a call to the dispatcher, which may copy at most
     * {@value #DISPATCHED_STACK_WORDS} stack words to another core.
     */
    void emitShimCallThrough(StringBuilder output, FrameLayout frame, String dispatcher, String functionName,
                             List<WordSource> words) {
        if (words.size() - 4 > DISPATCHED_STACK_WORDS) {
            throw new CompileException("Native call " + functionName + " takes " + words.size()
                    + " argument words; a call handed to another core takes at most " + (4 + DISPATCHED_STACK_WORDS));
        }
        emitShimCall(output, frame, words, "    ldr r12, =" + functionName + "\n    bl " + dispatcher + "\n");
    }

    private void emitShimCall(StringBuilder output, FrameLayout frame, List<WordSource> words, String call) {
        int total = words.size();
        int extra = Math.max(0, total - 4);
        int reserved = alignStack(extra * WORD);
        if (reserved > 0) {
            output.append("    sub sp, sp, #").append(reserved).append('\n');
            for (int i = 4; i < total; i++) {
                loadWord(output, frame, words.get(i), "r0", reserved);
                emitStore(output, "r0", (i - 4) * WORD);
            }
        }
        for (int i = 0; i < Math.min(4, total); i++) {
            loadWord(output, frame, words.get(i), "r" + i, reserved);
        }
        output.append(call);
        if (reserved > 0) {
            output.append("    add sp, sp, #").append(reserved).append('\n');
        }
    }

    /**
     * {@code ldr Rd,[sp,#imm]} only encodes offsets up to 4095; a method with enough live
     * values/locals exceeds that easily. Past that, compute the address
     * in r12 (AAPCS "ip", always caller-saved/scratch, never used to hold a Java value here) instead.
     */
    void emitLoad(StringBuilder output, String destinationRegister, int offset) {
        if (offset <= 4095) {
            output.append("    ldr ").append(destinationRegister).append(", [sp, #").append(offset).append("]\n");
        } else {
            emitLoadImmediate(output, "r12", offset);
            output.append("    add r12, r12, sp\n")
                    .append("    ldr ").append(destinationRegister).append(", [r12]\n");
        }
    }

    /** See {@link #emitLoad}. */
    void emitStore(StringBuilder output, String sourceRegister, int offset) {
        if (offset <= 4095) {
            output.append("    str ").append(sourceRegister).append(", [sp, #").append(offset).append("]\n");
        } else {
            emitLoadImmediate(output, "r12", offset);
            output.append("    add r12, r12, sp\n")
                    .append("    str ").append(sourceRegister).append(", [r12]\n");
        }
    }

    /** {@code bytes} rounded up to the 8-byte stack alignment AAPCS requires at every call. */
    int alignStack(int bytes) {
        return (bytes + 7) / 8 * 8;
    }
}
