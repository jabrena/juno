package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.ir.JunoType;
import io.github.jabrena.juno.ir.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Stack-slot moves, immediates and calls in GNU RV32 assembly. {@link #A}, {@link #B} and {@link #C} are scratch only
 * within one IR instruction, never across a call; that is all the storage model needs, as every value lives in its
 * stack slot.
 *
 * <p>There are two kinds of call. {@link #emitCCall} follows the {@code ilp32f} ABI the ESP32-P4 core is built with:
 * a {@code float} travels in {@code fa0}-{@code fa7}, everything else in {@code a0}-{@code a7} and then on the stack.
 * {@link #emitJavaCall} is for generated functions, whose argument words, a {@code float}'s bits included, all go
 * through {@code a0}-{@code a7} and then the stack; a function without {@code float} parameters or result, such as
 * every one the runtime calls back into, looks the same either way.
 *
 * @since 0.3.0
 */
final class RiscvEmitter {
    /** The primary scratch register; every call clobbers it. */
    static final String A = "t0";
    /** The secondary scratch register. */
    static final String B = "t1";
    /** A third scratch register, free outside the argument staging of a call; also a call's first argument and result. */
    static final String C = "a0";
    /** The second register of a two-word result. */
    static final String RESULT_HIGH = "a1";
    /** Bytes of one Java word. */
    static final int WORD = FrameLayout.WORD;
    /** Argument words passed in integer registers; the rest go on the stack, below the caller's slots. */
    static final int REGISTER_ARGUMENT_WORDS = 8;
    /** Largest offset a load, store or {@code addi} encodes (a signed 12-bit immediate). */
    static final int MAX_OFFSET = 2047;

    private static final int FLOAT_ARGUMENT_REGISTERS = 8;
    /** Address scratch for out-of-range offsets, used by nothing else. */
    private static final String ADDRESS = "t3";

    private final Map<String, String> stringLiteralSymbols;
    private int labelCounter;
    /** Bytes at the bottom of the current frame, below its slots, that hold outgoing stack arguments. */
    private int slotBase;
    /** The most outgoing stack-argument bytes any call in the current method has needed. */
    private int stackArgumentBytes;

    RiscvEmitter(Map<String, String> stringLiteralSymbols) {
        this.stringLiteralSymbols = stringLiteralSymbols;
    }

    /** One argument word of a call to a generated function, able to load itself into a register. */
    @FunctionalInterface
    interface JavaWord {
        void load(StringBuilder output, FrameLayout frame, String register);
    }

    String newLabel(String prefix) {
        return prefix + labelCounter++;
    }

    /** The label counter, for {@link #rewindLabels} to restore when a method is emitted a second time. */
    int labelMark() {
        return labelCounter;
    }

    void rewindLabels(int mark) {
        labelCounter = mark;
    }

    /** Starts a method whose slots sit {@code outgoingBytes} above {@code sp}, below which its stack arguments go. */
    void beginFrame(int outgoingBytes) {
        slotBase = outgoingBytes;
        stackArgumentBytes = 0;
    }

    /** The outgoing stack-argument bytes the current method's calls have needed so far. */
    int stackArgumentBytes() {
        return stackArgumentBytes;
    }

    void loadImmediate(StringBuilder output, String register, int value) {
        output.append("    li ").append(register).append(", ").append(value).append('\n');
    }

    void loadAddress(StringBuilder output, String register, String symbol) {
        output.append("    la ").append(register).append(", ").append(symbol).append('\n');
    }

    void loadStringAddress(StringBuilder output, String register, String literal) {
        loadAddress(output, register, Objects.requireNonNull(stringLiteralSymbols.get(literal)));
    }

    void load(StringBuilder output, FrameLayout frame, String register, Value value) {
        Integer constant = frame.constant(value);
        if (constant != null) {
            loadImmediate(output, register, constant);
        } else {
            loadSlot(output, register, frame.valueOffset(value));
        }
    }

    void store(StringBuilder output, FrameLayout frame, String register, Value value) {
        storeSlot(output, register, frame.valueOffset(value));
    }

    /** Loads a {@code long}/{@code double} value's low word into {@code low} and its high word into {@code high}. */
    void load64(StringBuilder output, FrameLayout frame, String low, String high, Value value) {
        loadSlot(output, low, frame.valueOffset(value));
        loadSlot(output, high, frame.valueOffset(value) + WORD);
    }

    void store64(StringBuilder output, FrameLayout frame, String low, String high, Value value) {
        storeSlot(output, low, frame.valueOffset(value));
        storeSlot(output, high, frame.valueOffset(value) + WORD);
    }

    void loadSlot(StringBuilder output, String register, int offset) {
        accessFrame(output, "lw", register, slotBase + offset);
    }

    void storeSlot(StringBuilder output, String register, int offset) {
        accessFrame(output, "sw", register, slotBase + offset);
    }

    /** Loads the word {@code offset} bytes above {@code sp}, outside the slots. */
    void loadFrameWord(StringBuilder output, String register, int offset) {
        accessFrame(output, "lw", register, offset);
    }

    /** Stores the word {@code offset} bytes above {@code sp}, outside the slots. */
    void storeFrameWord(StringBuilder output, String register, int offset) {
        accessFrame(output, "sw", register, offset);
    }

    private void accessFrame(StringBuilder output, String instruction, String register, int offset) {
        memory(output, instruction, register, "sp", offset);
    }

    /** {@code register = *(base + offset)}, a word at a non-negative {@code offset}. */
    void loadWordAt(StringBuilder output, String register, String base, int offset) {
        memory(output, "lw", register, base, offset);
    }

    /** {@code *(base + offset) = register}, a word at a non-negative {@code offset}. */
    void storeWordAt(StringBuilder output, String register, String base, int offset) {
        memory(output, "sw", register, base, offset);
    }

    private void memory(StringBuilder output, String instruction, String register, String base, int offset) {
        if (offset > MAX_OFFSET) {
            loadImmediate(output, ADDRESS, offset);
            output.append("    add ").append(ADDRESS).append(", ").append(ADDRESS).append(", ").append(base).append('\n');
            memory(output, instruction, register, ADDRESS, 0);
            return;
        }
        output.append("    ").append(instruction).append(' ').append(register).append(", ").append(offset)
                .append('(').append(base).append(")\n");
    }

    void loadWord(StringBuilder output, FrameLayout frame, WordSource word, String register) {
        switch (word) {
            case WordSource.FromValue source -> load(output, frame, register, source.value());
            case WordSource.FloatBits source -> load(output, frame, register, source.value());
            case WordSource.FromValueLow source -> loadSlot(output, register, frame.valueOffset(source.value()));
            case WordSource.FromValueHigh source ->
                    loadSlot(output, register, frame.valueOffset(source.value()) + WORD);
            case WordSource.StringAddress address -> loadStringAddress(output, register, address.literal());
            case WordSource.Immediate immediate -> loadImmediate(output, register, immediate.value());
            case WordSource.Padding ignored -> loadImmediate(output, register, 0);
        }
    }

    /**
     * Calls the C function {@code function} through the {@code ilp32f} ABI. A {@code float} takes the next free
     * {@code fa} register and only falls back to an integer position once all eight are taken. A {@code long} or
     * {@code double} takes the next two integer positions whatever their parity, so the table's padding words are left
     * out; it may be split between {@code a7} and the stack, but one wholly on the stack starts at an even word.
     */
    void emitCCall(StringBuilder output, FrameLayout frame, String function, List<WordSource> words) {
        List<WordSource> integers = new ArrayList<>();
        List<Value> floats = new ArrayList<>();
        for (WordSource word : words) {
            switch (word) {
                case WordSource.Padding ignored -> { }
                case WordSource.FromValue source when source.value().type() == JunoType.FLOAT32
                        && floats.size() < FLOAT_ARGUMENT_REGISTERS -> floats.add(source.value());
                case WordSource.FromValueLow low -> {
                    if (integers.size() > REGISTER_ARGUMENT_WORDS && integers.size() % 2 != 0) {
                        integers.add(new WordSource.Padding());
                    }
                    integers.add(low);
                }
                default -> integers.add(word);
            }
        }
        for (int index = 0; index < floats.size(); index++) {
            loadFloat(output, frame, "fa" + index, floats.get(index));
        }
        emitJavaCall(output, frame, function, javaWords(integers));
    }

    /** Calls the generated function {@code label}, passing every word through the integer registers and the stack. */
    void emitJavaCall(StringBuilder output, FrameLayout frame, String label, List<JavaWord> words) {
        int stackWords = Math.max(0, words.size() - REGISTER_ARGUMENT_WORDS);
        for (int index = 0; index < stackWords; index++) {
            words.get(REGISTER_ARGUMENT_WORDS + index).load(output, frame, A);
            storeFrameWord(output, A, index * WORD);
        }
        stackArgumentBytes = Math.max(stackArgumentBytes, stackWords * WORD);
        for (int index = 0; index < words.size() - stackWords; index++) {
            words.get(index).load(output, frame, argumentRegister(index));
        }
        call(output, label);
    }

    List<JavaWord> javaWords(List<WordSource> words) {
        return words.stream()
                .<JavaWord>map(word -> (output, frame, register) -> loadWord(output, frame, word, register)).toList();
    }

    private void loadFloat(StringBuilder output, FrameLayout frame, String register, Value value) {
        if (frame.constant(value) != null) {
            load(output, frame, A, value);
            output.append("    fmv.w.x ").append(register).append(", ").append(A).append('\n');
        } else {
            accessFrame(output, "flw", register, slotBase + frame.valueOffset(value));
        }
    }

    /** Stores the one-word result of a C call: from {@code fa0} for a {@code float}, else from {@code a0}. */
    void storeCResult(StringBuilder output, FrameLayout frame, Value target) {
        if (target.type() == JunoType.FLOAT32) {
            accessFrame(output, "fsw", "fa0", slotBase + frame.valueOffset(target));
        } else {
            store(output, frame, C, target);
        }
    }

    void call(StringBuilder output, String function) {
        output.append("    call ").append(function).append('\n');
    }

    /** The register of integer argument word {@code index}, the same for the caller and the callee. */
    static String argumentRegister(int index) {
        return "a" + index;
    }
}
