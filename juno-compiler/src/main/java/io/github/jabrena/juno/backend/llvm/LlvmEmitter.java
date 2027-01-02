package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.ir.JunoType;
import io.github.jabrena.juno.ir.Value;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Writes LLVM IR text for one program, keeping the storage model of the assembly backends: every IR value lives in
 * its own {@code alloca} slot ({@code %v<id>}) and every JVM local in a word of {@code %locals}, which LLVM's
 * {@code mem2reg} and SROA passes then promote to registers. Every value is an {@code i32} word: a reference is a
 * 32-bit address and a {@code float} its bit pattern, and since Xtensa passes both in address registers, a shim
 * function taking {@code float} or a pointer is called with the same words. A {@code double} value has an {@code i64}
 * slot holding its bit pattern; a {@code long} is two {@code int} halves in the IR, so it has two word slots, except at
 * a call, field or array boundary, where it is one {@code i64} value. Arithmetic bitcasts the words to {@code float}
 * and {@code double} and joins the halves to an {@code i64} only for the operation itself.
 *
 * @since 0.3.0
 */
final class LlvmEmitter {
    private final Architecture architecture;
    private final Map<String, String> stringLiteralSymbols;
    private final Set<String> definedFunctions;
    private final Map<String, String> functionDeclarations = new LinkedHashMap<>();
    private final Map<String, String> dataDeclarations = new LinkedHashMap<>();
    private int temporaries;
    private int labels;

    /**
     * @param architecture the instruction set LLVM generates for, which names it in diagnostics
     * @param stringLiteralSymbols the data symbol of each string literal, from the program layout
     * @param definedFunctions the symbols this module defines, so calls to them need no declaration
     */
    LlvmEmitter(Architecture architecture, Map<String, String> stringLiteralSymbols, Set<String> definedFunctions) {
        this.architecture = architecture;
        this.stringLiteralSymbols = stringLiteralSymbols;
        this.definedFunctions = definedFunctions;
    }

    /** Starts numbering temporaries and labels afresh for the next function. */
    void beginFunction() {
        temporaries = 0;
        labels = 0;
    }

    String temporary() {
        return "%t" + temporaries++;
    }

    String newLabel(String prefix) {
        return prefix + "." + labels++;
    }

    static String slot(Value value) {
        return "%v" + value.id();
    }

    /** Loads {@code value}'s word into a fresh temporary and returns it. */
    String load(StringBuilder output, Value value) {
        requireWord(value);
        String result = temporary();
        output.append("  ").append(result).append(" = load i32, ptr ").append(slot(value)).append(", align 4\n");
        return result;
    }

    /** Stores the {@code i32} operand {@code word} into {@code value}'s slot. */
    void store(StringBuilder output, String word, Value value) {
        requireWord(value);
        output.append("  store i32 ").append(word).append(", ptr ").append(slot(value)).append(", align 4\n");
    }

    /** Loads wide {@code value}'s two words, as one {@code i64}, into a fresh temporary and returns it. */
    String loadWide(StringBuilder output, Value value) {
        String result = temporary();
        output.append("  ").append(result).append(" = load i64, ptr ").append(slot(value)).append(", align 4\n");
        return result;
    }

    void storeWide(StringBuilder output, String wide, Value value) {
        output.append("  store i64 ").append(wide).append(", ptr ").append(slot(value)).append(", align 4\n");
    }

    /** The low ({@code shift} 0) or high ({@code shift} 32) word of the {@code i64} operand {@code wide}. */
    String half(StringBuilder output, String wide, int shift) {
        String shifted = wide;
        if (shift != 0) {
            shifted = temporary();
            output.append("  ").append(shifted).append(" = lshr i64 ").append(wide).append(", ").append(shift)
                    .append('\n');
        }
        String result = temporary();
        output.append("  ").append(result).append(" = trunc i64 ").append(shifted).append(" to i32\n");
        return result;
    }

    /** Joins the {@code i32} operands {@code low} and {@code high} into one {@code i64}. */
    String join(StringBuilder output, String low, String high) {
        String lowWide = cast(output, "zext", "i32", low, "i64");
        String highWide = cast(output, "zext", "i32", high, "i64");
        String shifted = temporary();
        String wide = temporary();
        output.append("  ").append(shifted).append(" = shl i64 ").append(highWide).append(", 32\n")
                .append("  ").append(wide).append(" = or i64 ").append(shifted).append(", ").append(lowWide)
                .append('\n');
        return wide;
    }

    /** Loads the {@code long} whose halves are {@code low} and {@code high} as one {@code i64}. */
    String loadLong(StringBuilder output, Value low, Value high) {
        return join(output, load(output, low), load(output, high));
    }

    /** Stores the {@code i64} operand {@code wide} into the {@code long} halves {@code low} and {@code high}. */
    void storeLong(StringBuilder output, String wide, Value low, Value high) {
        store(output, half(output, wide, 0), low);
        store(output, half(output, wide, 32), high);
    }

    /** Loads {@code value}'s word as a {@code float}. */
    String loadFloat(StringBuilder output, Value value) {
        return cast(output, "bitcast", "i32", load(output, value), "float");
    }

    void storeFloat(StringBuilder output, String single, Value value) {
        store(output, cast(output, "bitcast", "float", single, "i32"), value);
    }

    /** Loads {@code value}'s two words as a {@code double}. */
    String loadDouble(StringBuilder output, Value value) {
        return cast(output, "bitcast", "i64", loadWide(output, value), "double");
    }

    void storeDouble(StringBuilder output, String precise, Value value) {
        storeWide(output, cast(output, "bitcast", "double", precise, "i64"), value);
    }

    /** {@code <conversion> <from> value to <to>}, e.g. {@code sitofp i32 %t0 to float}. */
    String cast(StringBuilder output, String conversion, String from, String value, String to) {
        String result = temporary();
        output.append("  ").append(result).append(" = ").append(conversion).append(' ').append(from).append(' ')
                .append(value).append(" to ").append(to).append('\n');
        return result;
    }

    /** The {@code i32} or {@code i64} LLVM type of {@code value}'s slot. */
    static String slotType(Value value) {
        return value.type().isWide() ? "i64" : "i32";
    }

    /** The integer LLVM type used when a native pointer crosses the target boundary. */
    String pointerIntegerType() {
        return architecture == Architecture.AVR ? "i16" : "i32";
    }

    /** Loads {@code value} as its slot type: an {@code i32} word or an {@code i64}. */
    String loadAny(StringBuilder output, Value value) {
        return value.type().isWide() ? loadWide(output, value) : load(output, value);
    }

    /** Stores {@code operand}, of {@code value}'s slot type, into {@code value}'s slot. */
    void storeAny(StringBuilder output, String operand, Value value) {
        if (value.type().isWide()) {
            storeWide(output, operand, value);
        } else {
            store(output, operand, value);
        }
    }

    void requireWord(Value value) {
        if (value.type().isWide()) {
            throw unsupported("long/double value %v" + value.id());
        }
    }

    /** An {@code i32} operand for one argument word of a call. */
    String word(StringBuilder output, WordSource source) {
        return switch (source) {
            case WordSource.FromValue fromValue -> load(output, fromValue.value());
            case WordSource.FloatBits bits -> load(output, bits.value());
            case WordSource.Immediate immediate -> Integer.toString(immediate.value());
            case WordSource.Padding ignored -> "0";
            case WordSource.StringAddress address -> stringAddress(output, address.literal());
            case WordSource.FromValueLow low -> half(output, loadWide(output, low.value()), 0);
            case WordSource.FromValueHigh high -> half(output, loadWide(output, high.value()), 32);
        };
    }

    /**
     * The arguments of a call to a C function whose parameters are {@code words}. Everywhere but on RISC-V the C code
     * takes every argument word in an integer register, or its {@code JUNO_ASM_ABI} attribute makes it so, and each
     * word is an {@code i32}. RISC-V's {@code ilp32f} ABI takes a {@code float} in an FP register and packs 64-bit
     * arguments without the table's padding words, so there LLVM gets the C types and applies the ABI itself.
     */
    CArguments cArguments(StringBuilder output, List<WordSource> words) {
        List<String> types = new ArrayList<>(words.size());
        List<String> operands = new ArrayList<>(words.size());
        for (WordSource word : words) {
            if (architecture != Architecture.RISCV32) {
                types.add("i32");
                operands.add(word(output, word));
                continue;
            }
            switch (word) {
                case WordSource.Padding ignored -> { }
                case WordSource.FromValue source when source.value().type() == JunoType.FLOAT32 -> {
                    types.add("float");
                    operands.add(loadFloat(output, source.value()));
                }
                case WordSource.FromValueLow low -> {
                    types.add("i64");
                    operands.add(loadWide(output, low.value()));
                }
                // The i64 of the low word ahead of it carries both.
                case WordSource.FromValueHigh ignored -> { }
                default -> {
                    types.add("i32");
                    operands.add(word(output, word));
                }
            }
        }
        return new CArguments(List.copyOf(types), List.copyOf(operands));
    }

    /** Whether C code returns a {@code float} in an FP register, so a call must be declared to return one. */
    boolean returnsFloatsInFloatRegisters() {
        return architecture == Architecture.RISCV32;
    }

    /** The LLVM types and operands of one C call's arguments. */
    record CArguments(List<String> types, List<String> operands) {
        static final CArguments NONE = new CArguments(List.of(), List.of());
    }

    String stringAddress(StringBuilder output, String literal) {
        String symbol = Objects.requireNonNull(stringLiteralSymbols.get(literal), "string literal symbol");
        return dataAddress(output, symbol);
    }

    /** The address of the data symbol {@code symbol}, which the program layout's data sections define, as a word. */
    String dataAddress(StringBuilder output, String symbol) {
        String result = temporary();
        output.append("  ").append(result).append(" = ptrtoint ptr ").append(dataSymbol(symbol))
                .append(" to i32\n");
        return result;
    }

    /** {@code @symbol}, declared as external data: the layout's sections are appended to the generated assembly. */
    String dataSymbol(String symbol) {
        String type = symbol.equals("juno_gc_stack_top") ? pointerIntegerType() : "i32";
        int alignment = architecture == Architecture.AVR ? 2 : 4;
        dataDeclarations.putIfAbsent(symbol, "@" + symbol + " = external global " + type + ", align " + alignment);
        return "@" + symbol;
    }

    /** A pointer to the byte {@code offset} bytes past the address in the word {@code base}. */
    String address(StringBuilder output, String base, int offset) {
        String pointer = temporary();
        output.append("  ").append(pointer).append(" = inttoptr i32 ").append(base).append(" to ptr\n");
        if (offset == 0) {
            return pointer;
        }
        String moved = temporary();
        output.append("  ").append(moved).append(" = getelementptr i8, ptr ").append(pointer).append(", i32 ")
                .append(offset).append('\n');
        return moved;
    }

    /** Calls {@code function} with {@code i32} arguments; returns its {@code i32} result. */
    String callWord(StringBuilder output, String function, List<String> arguments) {
        return call(output, "i32", function, words(arguments), arguments);
    }

    /** Calls {@code function} with {@code types[i] operands[i]} arguments; returns its {@code returnType} result. */
    String call(StringBuilder output, String returnType, String function, List<String> types,
                List<String> operands) {
        String result = temporary();
        output.append("  ").append(result).append(" = ");
        appendCall(output, returnType, function, types, operands);
        return result;
    }

    /** Calls {@code function} with {@code i32} arguments, ignoring any result. */
    void callVoid(StringBuilder output, String function, List<String> arguments) {
        callVoid(output, function, words(arguments), arguments);
    }

    /** Calls {@code function} with {@code types[i] operands[i]} arguments, ignoring any result. */
    void callVoid(StringBuilder output, String function, List<String> types, List<String> operands) {
        output.append("  ");
        appendCall(output, "void", function, types, operands);
    }

    void callVoid(StringBuilder output, String function) {
        callVoid(output, function, List.of());
    }

    /** Calls a shim function that never returns, then ends the block: the code after it is unreachable. */
    void callNoReturn(StringBuilder output, String function) {
        callVoid(output, function);
        output.append("  unreachable\n");
    }

    private List<String> words(List<String> arguments) {
        return Collections.nCopies(arguments.size(), "i32");
    }

    /**
     * Each call names its full function type, so one symbol may be called with different word counts or result
     * types (a shim function whose result an intrinsic ignores); the declaration records the first.
     */
    private void appendCall(StringBuilder output, String returnType, String function, List<String> types,
                            List<String> operands) {
        List<String> arguments = new ArrayList<>(operands.size());
        for (int index = 0; index < operands.size(); index++) {
            arguments.add(types.get(index) + " " + operands.get(index));
        }
        String parameters = String.join(", ", types);
        if (!definedFunctions.contains(function)) {
            functionDeclarations.putIfAbsent(function,
                    "declare " + returnType + " @" + function + "(" + parameters + ")");
        }
        output.append("call ").append(returnType).append(" (").append(parameters).append(") @").append(function)
                .append('(').append(String.join(", ", arguments)).append(")\n");
    }

    /** The declarations of every external function and data symbol the module's code used. */
    void appendDeclarations(StringBuilder output) {
        for (String declaration : dataDeclarations.values()) {
            output.append(declaration).append('\n');
        }
        for (String declaration : functionDeclarations.values()) {
            output.append(declaration).append('\n');
        }
    }

    CompileException unsupported(String detail) {
        return architecture.unsupported("LLVM backend: " + detail);
    }
}
