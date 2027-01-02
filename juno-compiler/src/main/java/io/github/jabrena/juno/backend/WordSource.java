package io.github.jabrena.juno.backend;

import io.github.jabrena.juno.ir.Value;

import java.util.ArrayList;
import java.util.List;

/**
 * One argument word of a call: Juno's calling convention passes every argument as 32-bit words, in order.
 *
 * @since 0.1.0
 */
public sealed interface WordSource {
    /**
     * Every 32-bit word an argument list passes, in order: a {@code long}/{@code double} contributes its low then
     * high word, matching the JVM's two local slots in the callee's parameter spill.
     */
    static List<WordSource> argumentWords(List<Value> arguments) {
        List<WordSource> words = new ArrayList<>();
        for (Value argument : arguments) {
            if (argument.type().isWide()) {
                words.add(new WordSource.FromValueLow(argument));
                words.add(new WordSource.FromValueHigh(argument));
            } else {
                words.add(new WordSource.FromValue(argument));
            }
        }
        return words;
    }

    record FromValue(Value value) implements WordSource {
    }

    /** A {@code float}'s raw bits for a runtime function that declares the parameter as an {@code int}. */
    record FloatBits(Value value) implements WordSource {
    }

    record FromValueLow(Value value) implements WordSource {
    }

    record FromValueHigh(Value value) implements WordSource {
    }

    record StringAddress(String literal) implements WordSource {
    }

    record Immediate(int value) implements WordSource {
    }

    /**
     * The unused word ahead of a {@code long}/{@code double} that would otherwise start at an odd word. ABIs that align
     * 64-bit arguments pass it as 0; one that packs argument words (RISC-V's) leaves it out.
     */
    record Padding() implements WordSource {
    }
}
