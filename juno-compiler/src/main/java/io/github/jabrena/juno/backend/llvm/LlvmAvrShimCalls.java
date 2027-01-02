package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.backend.runtime.AvrShimThunks;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Runtime-shim calls on AVR, which go through the same word-interface thunks as the AVR assembly backend's (see
 * {@link AvrShimThunks}). avr-gcc passes a {@code const char*} in r24-r25, a {@code uint8_t} in r24 and an
 * {@code int64_t} in r18-r25, so calling a shim function with one {@code i32} per Java word hands it the wrong
 * registers: a string arrives as a null pointer, a {@code long} with its words swapped, a pin number as 0. Instead
 * the generated code stores the words in {@code juno_avr_args}, which this module defines, and calls
 * {@code juno_avr_thunk_<function>()} without arguments; the thunk reads each word back with the function's declared
 * type and returns its result in r22-r25 ({@code i32}) or r18-r25 ({@code i64}), as an LLVM call on AVR expects.
 *
 * @since 0.3.0
 */
final class LlvmAvrShimCalls {
    private final AvrShimThunks thunks = new AvrShimThunks();
    private final Set<String> functions = new TreeSet<>();
    private int argumentWords;

    /**
     * Stores {@code arguments} in {@code juno_avr_args} and returns the thunk that calls {@code function} with them;
     * the caller calls it with no arguments.
     */
    String route(StringBuilder output, String function, List<String> arguments) {
        String callee = thunks.callee(function);
        functions.add(callee);
        argumentWords = Math.max(argumentWords, arguments.size());
        for (int index = 0; index < arguments.size(); index++) {
            output.append("  store i32 ").append(arguments.get(index)).append(", ptr ");
            if (index == 0) {
                output.append("@juno_avr_args");
            } else {
                output.append("getelementptr inbounds (i32, ptr @juno_avr_args, i16 ").append(index).append(')');
            }
            output.append(", align 1\n");
        }
        return thunks.thunkName(callee);
    }

    /** Defines {@code juno_avr_args}, large enough for the widest call routed. */
    void appendArgumentArea(StringBuilder module) {
        module.append("@juno_avr_args = global [").append(Math.max(1, argumentWords))
                .append(" x i32] zeroinitializer, align 1\n\n");
    }

    /** Every shim function called through a thunk, in name order: the shim generates one thunk each. */
    Set<String> functions() {
        return Collections.unmodifiableSet(functions);
    }

    /** The size of {@code juno_avr_args}, in words. */
    int argumentWords() {
        return argumentWords;
    }
}
