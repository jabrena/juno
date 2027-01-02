package io.github.jabrena.juno.backend;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.backend.runtime.InputStreamRoute;
import io.github.jabrena.juno.backend.runtime.MathRuntime;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.hardware.BoardModel;
import io.github.jabrena.juno.intrinsic.BigNumberMethods;
import io.github.jabrena.juno.intrinsic.Intrinsic;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.ThrowableTypes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Lowers each {@link IrInstruction.IntrinsicCall} to assembly. Nearly every intrinsic is the same
 * shape — load a few argument words, {@code bl} one Arduino-core or runtime-shim function, store its
 * result — so each is registered here as data (a {@link ShimCall}: the function, where each argument
 * word comes from, what to do with the result, and which optional {@link ShimFeature}s the shim must
 * then include). The few that touch memory directly register a bespoke {@link Lowering}.
 * {@code java.lang.Math} intrinsics are lowered generically from their IR argument types instead.
 *
 * @since 0.1.0
 */
public final class IntrinsicLowering {
    private final BigNumberMethods bigNumberMethods = new BigNumberMethods();

    private final MathRuntime mathRuntime = new MathRuntime();

    /** Emits the code for one intrinsic call. */
    @FunctionalInterface
    private interface Lowering {
        void emit(StringBuilder output, FrameLayout frame, IrInstruction.IntrinsicCall call);
    }

    /** Where one AAPCS argument word of a {@link ShimCall} comes from, relative to the call. */
    private sealed interface Operand {
        WordSource resolve(IrInstruction.IntrinsicCall call);
    }

    private record Receiver() implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.FromValue(call.receiver().orElseThrow());
        }
    }

    private record Argument(int index) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.FromValue(call.arguments().get(index));
        }
    }

    /** A {@code float} argument the runtime function takes as its raw bits in an {@code int}. */
    private record ArgumentBits(int index) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.FloatBits(call.arguments().get(index));
        }
    }

    private record ArgumentLow(int index) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.FromValueLow(call.arguments().get(index));
        }
    }

    private record ArgumentHigh(int index) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.FromValueHigh(call.arguments().get(index));
        }
    }

    private record Literal(int index) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.StringAddress(call.literalArguments().get(index));
        }
    }

    /** One declared parameter of a call whose {@code String} parameters may be literals or runtime values. */
    private record Parameter(int parameter, List<Integer> stringParameters) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            int literalRank = call.literalArgumentIndexes().indexOf(parameter);
            if (literalRank >= 0) {
                return new WordSource.StringAddress(call.literalArguments().get(literalRank));
            }
            int skipped = (int) call.literalArgumentIndexes().stream().filter(index -> index < parameter).count();
            return new WordSource.FromValue(call.arguments().get(parameter - skipped));
        }
    }

    private record Immediate(int value) implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.Immediate(value);
        }
    }

    /** The word that keeps a 64-bit argument at an even word, as AAPCS requires. */
    private record Padding() implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return new WordSource.Padding();
        }
    }

    /** The first string argument, whether the front end kept it as a literal or a runtime value. */
    private record StringArgument() implements Operand {
        @Override
        public WordSource resolve(IrInstruction.IntrinsicCall call) {
            return call.literalArguments().isEmpty()
                    ? new WordSource.FromValue(call.arguments().get(0))
                    : new WordSource.StringAddress(call.literalArguments().get(0));
        }
    }

    /** What happens to a {@link ShimCall}'s result once the function returns. */
    private enum Result {
        /** {@code void}, or a value the program never reads. */
        NONE,
        /** One word in {@code r0}. */
        WORD,
        /** A {@code long}/{@code double} in {@code r0}/{@code r1}. */
        WIDE,
        /** A pin-backed handle ({@code DigitalOutput}, {@code Servo}): the call's value is its own pin argument. */
        FIRST_ARGUMENT
    }

    /** A plain AAPCS call to {@code function}. */
    private record ShimCall(String function, Result result, List<Operand> operands, Set<ShimFeature> features) {
    }

    /** The {@code BoardModel} queries, each true only on boards of its generation. */
    private static final Operand RECEIVER = new Receiver();
    private static final Operand STRING_ARGUMENT = new StringArgument();
    private static final Operand PADDING = new Padding();

    private final Map<Intrinsic, Lowering> lowerings = new EnumMap<>(Intrinsic.class);
    private final IntrinsicTarget target;
    private final Set<ShimFeature> features;
    private final Set<Intrinsic> usedMath;
    private final InputStreamRoute inputStreamRoute;
    private final RuntimeLockBracket lockBracket;
    private final Optional<String> nativeDispatcher;
    private final BoardModel boardModel;

    /**
     * @param board the board being compiled for: its {@code BoardModel} constant answers {@code MCU.getBoardModel()}
     *              and its UNO generation selects generation-specific pin handling
     * @param onboardSdChipSelect the target board's onboard microSD chip-select pin; empty when it has no socket
     * @param features collects every optional shim feature a lowered intrinsic needs
     * @param usedMath collects every {@code java.lang.Math} intrinsic lowered, for {@link MathRuntime#helpers}
     */
    public IntrinsicLowering(IntrinsicTarget target, CoreRuntime coreRuntime, Board board,
                      OptionalInt onboardSdChipSelect, Set<ShimFeature> features, Set<Intrinsic> usedMath,
                      boolean usesThreads, InputStreamRoute inputStreamRoute) {
        this(target, coreRuntime, board, onboardSdChipSelect, features, usedMath, usesThreads, inputStreamRoute,
                coreRuntime.carrierCount());
    }

    /** Creates the lowering with the effective carrier count selected by the runtime configuration. */
    public IntrinsicLowering(IntrinsicTarget target, CoreRuntime coreRuntime, Board board,
                      OptionalInt onboardSdChipSelect, Set<ShimFeature> features, Set<Intrinsic> usedMath,
                      boolean usesThreads, InputStreamRoute inputStreamRoute, int carrierCount) {
        this.boardModel = board.boardModel();
        this.target = target;
        this.features = features;
        this.usedMath = usedMath;
        this.inputStreamRoute = inputStreamRoute;
        this.lockBracket = new RuntimeLockBracket(target, usesThreads && carrierCount > 1);
        this.nativeDispatcher = usesThreads ? coreRuntime.nativeCallDispatcher(carrierCount) : Optional.empty();
        registerExceptions();
        registerGpio(coreRuntime, onboardSdChipSelect, usesThreads);
        registerThreads(usesThreads);
        registerAtomics();
        registerStructuredTasks();
        registerScopedValues();
        registerUuid();
        registerDatagram();
        registerSocket();
        registerLocalDateTime();
        registerMonitors();
        registerConcurrency();
        registerSerial();
        registerStrings();
        registerSystem();
        registerStorage();
        registerPeripherals();
        registerHttpClients();
        registerEmail();
        registerJson();
        registerHttpServer();
    }

    public void emit(StringBuilder output, FrameLayout frame, IrInstruction.IntrinsicCall call) {
        if (mathRuntime.isMath(call.intrinsic())) {
            emitMathCall(output, frame, call);
            return;
        }
        if (bigNumberMethods.isBigNumber(call.intrinsic())) {
            emitBigNumberCall(output, frame, call);
            return;
        }
        Lowering lowering = lowerings.get(call.intrinsic());
        if (lowering == null) {
            throw target.unsupported("intrinsic " + call.intrinsic());
        }
        lowering.emit(output, frame, call);
    }

    private void registerExceptions() {
        lowerings.put(Intrinsic.THROWABLE_SET_MESSAGE, (output, frame, call) -> target.storeObjectWord(output, frame,
                call.receiver().orElseThrow(), ThrowableTypes.MESSAGE_OFFSET, call.arguments().get(0)));
        lowerings.put(Intrinsic.THROWABLE_GET_MESSAGE, (output, frame, call) -> target.loadObjectWord(output, frame,
                call.receiver().orElseThrow(), ThrowableTypes.MESSAGE_OFFSET, call.target()));
        shim(Intrinsic.THROW_DISPATCH, "juno_throw_dispatch", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.THROW_RAISE, "juno_throw_raise", Result.NONE, List.of(arg(0)), ShimFeature.EXCEPTIONS);
        shim(Intrinsic.THROW_PENDING, "juno_throw_pending", Result.WORD, List.of(), ShimFeature.EXCEPTIONS);
        shim(Intrinsic.THROW_CATCH, "juno_throw_catch", Result.WORD, List.of(arg(0)), ShimFeature.EXCEPTIONS);
    }

    /** Board-side {@code java.lang.System} methods supplied by Juno rather than the host JDK. */
    private void registerSystem() {
        shim(Intrinsic.SYSTEM_ARRAYCOPY_WORDS, "juno_system_arraycopy_words", Result.NONE,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.SYSTEM_ARRAYCOPY);
    }

    /**
     * {@code java.net} datagrams over the program's single UDP socket. Every socket call can fail, and a receive can
     * time out, so each one raises a JDK exception; the packet and address handles live in arena blocks.
     */
    private void registerDatagram() {
        ShimFeature[] runtime = {ShimFeature.UDP, ShimFeature.EXCEPTIONS, ShimFeature.DATAGRAM};
        shim(Intrinsic.INET_ADDRESS_GET_BY_ADDRESS, "juno_inet_address_get_by_address", Result.WORD,
                List.of(arg(0)), runtime);
        shim(Intrinsic.INET_ADDRESS_EQUALS, "juno_inet_address_equals", Result.WORD, List.of(RECEIVER, arg(0)),
                runtime);
        shim(Intrinsic.INET_ADDRESS_TO_STRING, "juno_inet_address_to_string", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.DATAGRAM_PACKET_NEW_RECEIVE, "juno_datagram_packet_new_receive", Result.WORD,
                List.of(arg(0), arg(1)), runtime);
        shim(Intrinsic.DATAGRAM_PACKET_NEW_SEND, "juno_datagram_packet_new_send", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3)), runtime);
        shim(Intrinsic.DATAGRAM_PACKET_GET_DATA, "juno_datagram_packet_get_data", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.DATAGRAM_PACKET_GET_LENGTH, "juno_datagram_packet_get_length", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.DATAGRAM_PACKET_SET_LENGTH, "juno_datagram_packet_set_length", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_PACKET_GET_ADDRESS, "juno_datagram_packet_get_address", Result.WORD,
                List.of(RECEIVER), runtime);
        shim(Intrinsic.DATAGRAM_PACKET_SET_ADDRESS, "juno_datagram_packet_set_address", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_PACKET_GET_PORT, "juno_datagram_packet_get_port", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.DATAGRAM_PACKET_SET_PORT, "juno_datagram_packet_set_port", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_SOCKET_NEW, "juno_datagram_socket_new", Result.WORD, List.of(arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_SOCKET_SEND, "juno_datagram_socket_send", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_SOCKET_RECEIVE, "juno_datagram_socket_receive", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_SOCKET_SET_SO_TIMEOUT, "juno_datagram_socket_set_so_timeout", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.DATAGRAM_SOCKET_CLOSE, "juno_datagram_socket_close", Result.NONE, List.of(RECEIVER), runtime);
    }

    /**
     * {@code java.net.Socket} over the single TCP connection. The streams are the socket itself: {@code getOutputStream}
     * and {@code getInputStream} hand back its handle. A failed connect, write or read raises {@code IOException}.
     */
    private void registerSocket() {
        ShimFeature[] runtime = {ShimFeature.TCP, ShimFeature.EXCEPTIONS, ShimFeature.SOCKET};
        shim(Intrinsic.SOCKET_NEW, "juno_socket_new", Result.WORD, List.of(arg(0), arg(1)), runtime);
        shim(Intrinsic.SOCKET_GET_OUTPUT_STREAM, "juno_socket_get_output_stream", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.SOCKET_GET_INPUT_STREAM, "juno_socket_get_input_stream", Result.WORD, List.of(RECEIVER),
                runtime);
        shim(Intrinsic.SOCKET_SET_SO_TIMEOUT, "juno_socket_set_so_timeout", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.SOCKET_CLOSE, "juno_socket_close", Result.NONE, List.of(RECEIVER), runtime);
        shim(Intrinsic.SOCKET_OUTPUT_STREAM_WRITE, "juno_socket_output_stream_write", Result.NONE,
                List.of(RECEIVER, arg(0), arg(1), arg(2)), runtime);
        shim(Intrinsic.SOCKET_OUTPUT_STREAM_INIT, "juno_socket_output_stream_init", Result.NONE,
                List.of(RECEIVER), runtime);
        shim(Intrinsic.SOCKET_OUTPUT_STREAM_WRITE_BYTE, "juno_socket_output_stream_write_byte", Result.NONE,
                List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.SOCKET_OUTPUT_STREAM_CLOSE, "juno_socket_output_stream_close", Result.NONE,
                List.of(RECEIVER), runtime);
        shim(Intrinsic.SOCKET_OUTPUT_STREAM_FLUSH, "juno_socket_output_stream_flush", Result.NONE,
                List.of(RECEIVER), runtime);
    }

    private void registerUuid() {
        shim(Intrinsic.UUID_NEW, "juno_uuid_new", Result.WORD,
                List.of(new ArgumentLow(0), new ArgumentHigh(0), new ArgumentLow(1), new ArgumentHigh(1)),
                ShimFeature.UUID);
        shim(Intrinsic.UUID_RANDOM, "juno_uuid_random", Result.WORD, List.of(), ShimFeature.UUID,
                ShimFeature.UUID_RANDOM);
        shim(Intrinsic.UUID_GET_MOST_SIGNIFICANT_BITS, "juno_uuid_get_most_significant_bits", Result.WIDE,
                List.of(RECEIVER), ShimFeature.UUID);
        shim(Intrinsic.UUID_GET_LEAST_SIGNIFICANT_BITS, "juno_uuid_get_least_significant_bits", Result.WIDE,
                List.of(RECEIVER), ShimFeature.UUID);
        shim(Intrinsic.UUID_VERSION, "juno_uuid_version", Result.WORD, List.of(RECEIVER), ShimFeature.UUID);
        shim(Intrinsic.UUID_VARIANT, "juno_uuid_variant", Result.WORD, List.of(RECEIVER), ShimFeature.UUID);
        shim(Intrinsic.UUID_EQUALS, "juno_uuid_equals", Result.WORD, List.of(RECEIVER, arg(0)), ShimFeature.UUID);
        shim(Intrinsic.UUID_COMPARE_TO, "juno_uuid_compare_to", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.UUID);
        shim(Intrinsic.UUID_HASH_CODE, "juno_uuid_hash_code", Result.WORD, List.of(RECEIVER), ShimFeature.UUID);
        shim(Intrinsic.UUID_FROM_STRING, "juno_uuid_from_string", Result.WORD, List.of(STRING_ARGUMENT),
                ShimFeature.UUID, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.UUID_TO_STRING, "juno_uuid_to_string", Result.WORD, List.of(RECEIVER), ShimFeature.UUID);
    }

    private void registerLocalDateTime() {
        shim(Intrinsic.LOCAL_DATE_TIME_CONFIGURE, "juno_local_date_time_configure", Result.WORD, List.of(arg(0)),
                ShimFeature.LOCAL_DATE_TIME, ShimFeature.LOCAL_DATE_TIME_CONFIG, ShimFeature.SD);
        shim(Intrinsic.LOCAL_DATE_TIME_NOW, "juno_local_date_time_now", Result.WORD, List.of(),
                ShimFeature.LOCAL_DATE_TIME, ShimFeature.LOCAL_DATE_TIME_NOW, ShimFeature.WIFI, ShimFeature.SNTP);
        shim(Intrinsic.LOCAL_DATE_TIME_MIN, "juno_local_date_time_min", Result.WORD, List.of(),
                ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_YEAR, "juno_local_date_time_get_year", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_MONTH_VALUE, "juno_local_date_time_get_month_value", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_DAY_OF_MONTH, "juno_local_date_time_get_day_of_month", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_HOUR, "juno_local_date_time_get_hour", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_MINUTE, "juno_local_date_time_get_minute", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_GET_SECOND, "juno_local_date_time_get_second", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_EQUALS, "juno_local_date_time_equals", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_TO_STRING, "juno_local_date_time_to_string", Result.WORD,
                List.of(RECEIVER), ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.LOCAL_DATE_TIME_PLUS_HOURS, "juno_local_date_time_plus_hours", Result.WORD,
                List.of(RECEIVER, new ArgumentLow(0), new ArgumentHigh(0)), ShimFeature.LOCAL_DATE_TIME);
    }

    /** GPIO, clock, delay, random, and the onboard LED matrix. */
    @SuppressWarnings("EnumOrdinal") // The board ABI deliberately encodes BoardModel as its declared ordinal.
    private void registerGpio(CoreRuntime coreRuntime, OptionalInt onboardSdChipSelect, boolean usesThreads) {
        String pinMode = coreRuntime.gpioFunction("pinMode");
        String digitalWrite = coreRuntime.gpioFunction("digitalWrite");
        shim(Intrinsic.DIGITAL_OUTPUT_OF, pinMode, Result.FIRST_ARGUMENT, List.of(arg(0), immediate(1))); // OUTPUT
        shim(Intrinsic.GPIO_PIN_MODE, pinMode, Result.NONE, List.of(arg(0), arg(1)));
        shim(Intrinsic.DIGITAL_OUTPUT_HIGH, digitalWrite, Result.NONE, List.of(RECEIVER, immediate(1)));
        shim(Intrinsic.DIGITAL_OUTPUT_LOW, digitalWrite, Result.NONE, List.of(RECEIVER, immediate(0)));
        shim(Intrinsic.GPIO_DIGITAL_WRITE, digitalWrite, Result.NONE, List.of(arg(0), arg(1)));
        shim(Intrinsic.GPIO_DIGITAL_READ, coreRuntime.gpioFunction("digitalRead"), Result.WORD, List.of(arg(0)));
        shim(Intrinsic.GPIO_ANALOG_READ, coreRuntime.gpioFunction("analogRead"), Result.WORD, List.of(arg(0)));
        shim(Intrinsic.GPIO_PULSE_IN, "juno_pulse_in", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.GPIO_PULSE_IN);
        shim(Intrinsic.GPIO_ANALOG_WRITE, coreRuntime.gpioFunction("analogWrite"), Result.NONE,
                List.of(arg(0), arg(1)));
        shim(Intrinsic.GPIO_DIGITAL_PIN, "juno_gpio_digital_pin", Result.WORD,
                parameters(List.of(0), 0), ShimFeature.GPIO_PIN_LOOKUP, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.GPIO_ANALOG_PIN, "juno_gpio_analog_pin", Result.WORD,
                parameters(List.of(0), 0), ShimFeature.GPIO_PIN_LOOKUP, ShimFeature.EXCEPTIONS);
        lowerings.put(Intrinsic.GPIO_INPUT_MODE, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, coreRuntime.gpioInputMode(), value)));
        lowerings.put(Intrinsic.GPIO_OUTPUT_MODE, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, coreRuntime.gpioOutputMode(), value)));
        lowerings.put(Intrinsic.GPIO_INPUT_PULLUP_MODE, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, coreRuntime.gpioInputPullupMode(), value)));
        shim(Intrinsic.CLOCK_MILLIS, "millis", Result.WORD, List.of());
        shim(Intrinsic.CLOCK_MICROS, "micros", Result.WORD, List.of());
        shim(Intrinsic.REBOOT, "juno_reboot", Result.NONE, List.of(), ShimFeature.REBOOT);
        shim(Intrinsic.RANDOM_SEED, "juno_random_seed", Result.NONE, List.of(arg(0)), ShimFeature.RANDOM);
        shim(Intrinsic.RANDOM_NEXT_BOUND, "juno_random_next_bound", Result.WORD, List.of(arg(0)),
                ShimFeature.RANDOM);
        shim(Intrinsic.RANDOM_NEXT_RANGE, "juno_random_next_range", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.RANDOM);
        // With threads a delay is a sleep: the other threads run while this one waits.
        if (usesThreads) {
            shim(Intrinsic.DELAY_MILLIS, "juno_thread_delay", Result.NONE, List.of(arg(0)), ShimFeature.THREADS);
        } else {
            shim(Intrinsic.DELAY_MILLIS, coreRuntime.delayMillisFunction(), Result.NONE, List.of(arg(0)));
        }
        shim(Intrinsic.DELAY_MICROS, coreRuntime.delayMicrosFunction(), Result.NONE, List.of(arg(0)));
        lowerings.put(Intrinsic.GPIO_BUILTIN_LED, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, coreRuntime.builtinLedPin(), value)));
        lowerings.put(Intrinsic.LED_MATRIX_COLUMNS, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, coreRuntime.ledMatrixColumns(), value)));
        // A BoardModel constant is its ordinal, so the whole query is one immediate for the target board.
        lowerings.put(Intrinsic.BOARD_MODEL, (output, frame, call) -> call.target()
                .ifPresent(value -> target.storeImmediate(output, frame, boardModel.ordinal(), value)));
        // Board data: the onboard socket's chip select. The capability check keeps this off boards without one.
        lowerings.put(Intrinsic.BOARD_ONBOARD_SD_CHIP_SELECT, (output, frame, call) -> call.target().ifPresent(
                value -> target.storeImmediate(output, frame, onboardSdChipSelect.orElseThrow(() ->
                        new CompileException("This board has no onboard SD-card socket")), value)));
        shim(Intrinsic.LED_MATRIX_BEGIN, "juno_led_matrix_begin", Result.NONE, List.of(), ShimFeature.LED_MATRIX);
        shim(Intrinsic.LED_MATRIX_LOAD_FRAME, "juno_led_matrix_load_frame", Result.NONE,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.LED_MATRIX);
        shim(Intrinsic.LED_MATRIX_CLEAR, "juno_led_matrix_clear", Result.NONE, List.of(), ShimFeature.LED_MATRIX);
        shim(Intrinsic.MEMORY_ARENA_USED, "juno_memory_arena_used", Result.WORD, List.of(), ShimFeature.MEMORY);
        shim(Intrinsic.MEMORY_ARENA_CAPACITY, "juno_memory_arena_capacity", Result.WORD, List.of(),
                ShimFeature.MEMORY);
        shim(Intrinsic.MEMORY_ARENA_ALLOCATED, "juno_memory_arena_allocated", Result.WORD, List.of(),
                ShimFeature.MEMORY);
        shim(Intrinsic.MEMORY_ARENA_LIVE, "juno_memory_arena_live", Result.WORD, List.of(), ShimFeature.MEMORY);
        shim(Intrinsic.MEMORY_FLASH_USED, "juno_memory_flash_used", Result.WORD, List.of(), ShimFeature.FLASH);
        shim(Intrinsic.MEMORY_FLASH_CAPACITY, "juno_memory_flash_capacity", Result.WORD, List.of(),
                ShimFeature.FLASH);
        shim(Intrinsic.MEMORY_EXTERNAL_CAPACITY, "juno_memory_external_capacity", Result.WORD, List.of(),
                ShimFeature.MEMORY_EXTERNAL);
        shim(Intrinsic.MEMORY_EXTERNAL_FREE, "juno_memory_external_free", Result.WORD, List.of(),
                ShimFeature.MEMORY_EXTERNAL);
        shim(Intrinsic.MEMORY_EXTERNAL_LARGEST_FREE_BLOCK, "juno_memory_external_largest_free_block", Result.WORD,
                List.of(), ShimFeature.MEMORY_EXTERNAL);
        shim(Intrinsic.MEMORY_INTERNAL_FREE, "juno_memory_internal_free", Result.WORD, List.of(),
                ShimFeature.MEMORY_EXTERNAL);
        shim(Intrinsic.MEMORY_INTERNAL_LARGEST_FREE_BLOCK, "juno_memory_internal_largest_free_block", Result.WORD,
                List.of(), ShimFeature.MEMORY_EXTERNAL);
        shim(Intrinsic.PSRAM_ALLOCATE, "juno_psram_allocate", Result.WORD, List.of(arg(0)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_CAPACITY, "juno_psram_capacity", Result.WORD, List.of(arg(0)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_READ_BYTE, "juno_psram_read_byte", Result.WORD, List.of(arg(0), arg(1)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_WRITE_BYTE, "juno_psram_write_byte", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_READ, "juno_psram_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_WRITE, "juno_psram_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_RELEASE, "juno_psram_release", Result.WORD, List.of(arg(0)), ShimFeature.PSRAM);
        // One runtime function for every element type: the immediate is the element width in bytes.
        shim(Intrinsic.PSRAM_NEW_BYTE_ARRAY, "juno_psram_new_array", Result.WORD,
                List.of(arg(0), new Immediate(Byte.BYTES)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_NEW_SHORT_ARRAY, "juno_psram_new_array", Result.WORD,
                List.of(arg(0), new Immediate(Short.BYTES)), ShimFeature.PSRAM);
        shim(Intrinsic.PSRAM_NEW_INT_ARRAY, "juno_psram_new_array", Result.WORD,
                List.of(arg(0), new Immediate(Integer.BYTES)), ShimFeature.PSRAM);
        shim(Intrinsic.LANGUAGE_MODEL_BUNDLED, "juno_lm_bundled_model", Result.WORD, List.of(),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_READ_FLOATS, "juno_lm_read_floats", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_MULTIPLY_ROWS, "juno_lm_multiply_rows", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8)),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_ACCUMULATE_ROWS, "juno_lm_accumulate_rows", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), new ArgumentBits(7), arg(8), arg(9)),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_QUANTIZE_ROW, "juno_lm_quantize_row", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_EXPONENTIALS, "juno_lm_exponentials", Result.WORD,
                List.of(arg(0), arg(1), new ArgumentBits(2), new ArgumentBits(3)), ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_ATTEND, "juno_lm_attend", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), new ArgumentBits(9),
                        arg(10)),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_RMS_NORM, "juno_lm_rms_norm", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_ADD, "juno_lm_add", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.LANGUAGE_MODEL_RELU, "juno_lm_relu", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.LANGUAGE_MODEL);
        shim(Intrinsic.DECISION_MODEL_EVALUATE, "juno_dm_evaluate", Result.WORD,
                List.of(arg(0), arg(1)), ShimFeature.DECISION_MODEL);
        shim(Intrinsic.DECISION_MODEL_BEGIN_LINKED, "juno_dm_begin_linked", Result.WORD, List.of(),
                ShimFeature.DECISION_MODEL, ShimFeature.DECISION_MODEL_LINKED);
        shim(Intrinsic.DECISION_MODEL_BEGIN_EXTERNAL_MEMORY, "juno_dm_begin_external_memory", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.DECISION_MODEL, ShimFeature.DECISION_MODEL_PSRAM, ShimFeature.PSRAM);
        shim(Intrinsic.DECISION_MODEL_ACTIONS, "juno_dm_actions", Result.WORD, List.of(), ShimFeature.DECISION_MODEL);
        shim(Intrinsic.DECISION_MODEL_FEATURES, "juno_dm_features", Result.WORD, List.of(),
                ShimFeature.DECISION_MODEL);
        shim(Intrinsic.DECISION_MODEL_UNLOAD, "juno_dm_unload", Result.NONE, List.of(), ShimFeature.DECISION_MODEL);
    }

    /**
     * {@code java.lang.Thread}: virtual threads are the only thread the program may create, and each is one scheduler
     * call; sleep and yield alone need no scheduler.
     */
    private void registerThreads(boolean usesThreads) {
        shim(Intrinsic.THREAD_START_VIRTUAL, "juno_thread_start_virtual", Result.WORD, List.of(arg(0)),
                ShimFeature.THREADS, ShimFeature.THREAD_ENTRY);
        shim(Intrinsic.THREAD_JOIN, "juno_thread_join", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.THREAD_IS_ALIVE, "juno_thread_is_alive", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS);
        ShimFeature runtime = usesThreads ? ShimFeature.THREADS : ShimFeature.THREAD_BASICS;
        // A sleep in a program with threads can be interrupted, so it may leave InterruptedException pending.
        if (usesThreads) {
            shim(Intrinsic.THREAD_SLEEP, "juno_thread_sleep_interruptible", Result.NONE, wide(0),
                    ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        } else {
            shim(Intrinsic.THREAD_SLEEP, "juno_thread_sleep", Result.NONE, wide(0), runtime);
        }
        shim(Intrinsic.THREAD_YIELD, "juno_thread_yield", Result.NONE, List.of(), runtime);
        shim(Intrinsic.THREAD_INTERRUPT, "juno_thread_interrupt", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS,
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.THREAD_IS_INTERRUPTED, "juno_thread_is_interrupted", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
    }

    /** JDK 27 preview {@code StructuredTaskScope} operations; subtasks are preemptive, on the shared scheduler. */
    private void registerStructuredTasks() {
        ShimFeature[] taskRuntime = {ShimFeature.THREADS, ShimFeature.STRUCTURED_TASKS, ShimFeature.EXCEPTIONS};
        shim(Intrinsic.TASK_SCOPE_OPEN_DEFAULT, "juno_task_scope_open_default", Result.WORD, List.of(), taskRuntime);
        shim(Intrinsic.TASK_SCOPE_OPEN, "juno_task_scope_open", Result.WORD, List.of(arg(0)), taskRuntime);
        shim(Intrinsic.TASK_SCOPE_OPEN_CONFIG, "juno_task_scope_open_config", Result.WORD, List.of(arg(0)),
                taskRuntime);
        shim(Intrinsic.TASK_SCOPE_OPEN_WITH_CONFIG, "juno_task_scope_open_with_config", Result.WORD,
                List.of(arg(0), arg(1)), taskRuntime);
        shim(Intrinsic.TASK_SCOPE_FORK_CALLABLE, "juno_task_scope_fork_callable", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.THREADS, ShimFeature.STRUCTURED_TASKS,
                ShimFeature.EXCEPTIONS, ShimFeature.TASK_CALLABLE_ENTRY);
        shim(Intrinsic.TASK_SCOPE_FORK_RUNNABLE, "juno_task_scope_fork_runnable", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.THREADS, ShimFeature.STRUCTURED_TASKS,
                ShimFeature.EXCEPTIONS, ShimFeature.THREAD_ENTRY);
        shim(Intrinsic.TASK_SCOPE_JOIN, "juno_task_scope_join", Result.WORD, List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_SCOPE_IS_CANCELLED, "juno_task_scope_is_cancelled", Result.WORD,
                List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_GET, "juno_task_get", Result.WORD, List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_STATE, "juno_task_state", Result.WORD, List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_EXCEPTION, "juno_task_exception", Result.WORD, List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_SCOPE_CLOSE, "juno_task_scope_close", Result.NONE, List.of(RECEIVER), taskRuntime);
        shim(Intrinsic.TASK_CONFIGURATION_WITH_TIMEOUT, "juno_task_configuration_with_timeout", Result.WORD,
                List.of(RECEIVER, arg(0)), taskRuntime);
        // A Duration is its own word of milliseconds, with its own small runtime: an HTTP timeout needs no task runtime.
        shim(Intrinsic.DURATION_OF_MILLIS, "juno_duration_of_millis", Result.WORD, wide(0), ShimFeature.DURATION);
        shim(Intrinsic.DURATION_OF_SECONDS, "juno_duration_of_seconds", Result.WORD, wide(0), ShimFeature.DURATION);
        shim(Intrinsic.DURATION_TO_MILLIS, "juno_duration_to_millis", Result.WIDE, List.of(RECEIVER),
                ShimFeature.DURATION);
    }

    /** {@code java.lang.ScopedValue}: bindings are a chain of arena records entered on the calling thread's stack. */
    private void registerScopedValues() {
        shim(Intrinsic.SCOPED_VALUE_NEW, "juno_scoped_new", Result.WORD, List.of(), ShimFeature.SCOPED_VALUES);
        shim(Intrinsic.SCOPED_VALUE_WHERE, "juno_scoped_where", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.SCOPED_VALUES);
        shim(Intrinsic.SCOPED_CARRIER_WHERE, "juno_scoped_carrier_where", Result.WORD,
                List.of(RECEIVER, arg(0), arg(1)), ShimFeature.SCOPED_VALUES);
        shim(Intrinsic.SCOPED_VALUE_GET, "juno_scoped_get", Result.WORD, List.of(RECEIVER),
                ShimFeature.SCOPED_VALUES, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.SCOPED_VALUE_IS_BOUND, "juno_scoped_is_bound", Result.WORD, List.of(RECEIVER),
                ShimFeature.SCOPED_VALUES);
        shim(Intrinsic.SCOPED_VALUE_OR_ELSE, "juno_scoped_or_else", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.SCOPED_VALUES);
        shim(Intrinsic.SCOPED_CARRIER_RUN, "juno_scoped_run", Result.NONE, List.of(RECEIVER, arg(0)),
                ShimFeature.SCOPED_VALUES, ShimFeature.EXCEPTIONS, ShimFeature.THREAD_ENTRY);
        shim(Intrinsic.SCOPED_CARRIER_CALL, "juno_scoped_call", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.SCOPED_VALUES, ShimFeature.EXCEPTIONS, ShimFeature.SCOPED_CALL_ENTRY);
    }

    /** Intrinsic monitors share the scheduler's reentrant monitor table. */
    private void registerMonitors() {
        shim(Intrinsic.MONITOR_ENTER, "juno_monitor_enter", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.MONITOR_EXIT, "juno_monitor_exit", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_NEW, "juno_reentrant_lock_new", Result.WORD, List.of(),
                ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_LOCK, "juno_monitor_enter", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_TRY_LOCK, "juno_monitor_try_enter", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_UNLOCK, "juno_monitor_exit", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.MONITOR_WAIT, "juno_monitor_wait", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS,
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.MONITOR_NOTIFY, "juno_monitor_notify", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.MONITOR_NOTIFY_ALL, "juno_monitor_notify_all", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS);
    }

    /**
     * {@code Phaser}: an arena cell of registered parties, unarrived parties and phase. Only the interruptible await can
     * leave {@code InterruptedException} pending; the arrive-and-await calls wait without an interrupt check, as on the JDK.
     */
    private void registerPhaser() {
        shim(Intrinsic.PHASER_NEW, "juno_phaser_new", Result.WORD, List.of(), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_NEW_PARTIES, "juno_phaser_new_parties", Result.WORD, List.of(arg(0)), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_REGISTER, "juno_phaser_register", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_BULK_REGISTER, "juno_phaser_bulk_register", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.THREADS);
        shim(Intrinsic.PHASER_ARRIVE, "juno_phaser_arrive", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_ARRIVE_AND_DEREGISTER, "juno_phaser_arrive_and_deregister", Result.WORD,
                List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_ARRIVE_AND_AWAIT_ADVANCE, "juno_phaser_arrive_and_await", Result.WORD,
                List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_AWAIT_ADVANCE, "juno_phaser_await_advance", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.THREADS);
        shim(Intrinsic.PHASER_AWAIT_ADVANCE_INTERRUPTIBLY, "juno_phaser_await_advance_interruptibly", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.PHASER_GET_PHASE, "juno_phaser_get_phase", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_GET_REGISTERED_PARTIES, "juno_phaser_get_registered_parties", Result.WORD,
                List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.PHASER_GET_UNARRIVED_PARTIES, "juno_phaser_get_unarrived_parties", Result.WORD,
                List.of(RECEIVER), ShimFeature.THREADS);
    }

    /**
     * {@code Exchanger} and {@code ArrayBlockingQueue}: arena cells that hand references between threads. The waits
     * that can block leave {@code InterruptedException} pending; {@code offer} and {@code poll} never wait.
     */
    private void registerHandoffs() {
        shim(Intrinsic.EXCHANGER_NEW, "juno_exchanger_new", Result.WORD, List.of(), ShimFeature.THREADS);
        shim(Intrinsic.EXCHANGER_EXCHANGE, "juno_exchanger_exchange", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.BLOCKING_QUEUE_NEW, "juno_blocking_queue_new", Result.WORD, List.of(arg(0)),
                ShimFeature.THREADS);
        shim(Intrinsic.BLOCKING_QUEUE_PUT, "juno_blocking_queue_put", Result.NONE, List.of(RECEIVER, arg(0)),
                ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.BLOCKING_QUEUE_TAKE, "juno_blocking_queue_take", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.BLOCKING_QUEUE_OFFER, "juno_blocking_queue_offer", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.THREADS);
        shim(Intrinsic.BLOCKING_QUEUE_POLL, "juno_blocking_queue_poll", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.BLOCKING_QUEUE_SIZE, "juno_blocking_queue_size", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.BLOCKING_QUEUE_REMAINING_CAPACITY, "juno_blocking_queue_remaining_capacity", Result.WORD,
                List.of(RECEIVER), ShimFeature.THREADS);
    }

    /**
     * {@code CountDownLatch} and {@code Semaphore}: an arena counter each, waited on by polling with yield. Only the
     * blocking waits can leave {@code InterruptedException} pending.
     */
    private void registerConcurrency() {
        shim(Intrinsic.LATCH_NEW, "juno_latch_new", Result.WORD, List.of(arg(0)), ShimFeature.THREADS);
        shim(Intrinsic.LATCH_COUNT_DOWN, "juno_latch_count_down", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.LATCH_GET_COUNT, "juno_latch_get_count", Result.WIDE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.LATCH_AWAIT, "juno_latch_await", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS,
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.SEMAPHORE_NEW, "juno_semaphore_new", Result.WORD, List.of(arg(0)), ShimFeature.THREADS);
        shim(Intrinsic.SEMAPHORE_ACQUIRE, "juno_semaphore_acquire", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.SEMAPHORE_RELEASE, "juno_semaphore_release", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.SEMAPHORE_TRY_ACQUIRE, "juno_semaphore_try_acquire", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.SEMAPHORE_AVAILABLE_PERMITS, "juno_semaphore_available", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.BARRIER_NEW, "juno_barrier_new", Result.WORD, List.of(arg(0)), ShimFeature.THREADS);
        shim(Intrinsic.BARRIER_NEW_ACTION, "juno_barrier_new_action", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.THREADS, ShimFeature.THREAD_ENTRY);
        registerPhaser();
        registerHandoffs();
        shim(Intrinsic.BARRIER_AWAIT, "juno_barrier_await", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS,
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.BARRIER_GET_PARTIES, "juno_barrier_parties", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_NEW_CONDITION, "juno_lock_new_condition", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.CONDITION_AWAIT, "juno_condition_await", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS,
                ShimFeature.EXCEPTIONS);
        shim(Intrinsic.CONDITION_SIGNAL, "juno_condition_signal", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.CONDITION_SIGNAL_ALL, "juno_condition_signal_all", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_READ_WRITE_LOCK_NEW, "juno_rw_lock_new", Result.WORD, List.of(), ShimFeature.THREADS);
        shim(Intrinsic.READ_WRITE_LOCK_READ_LOCK, "juno_rw_read_lock", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.READ_WRITE_LOCK_WRITE_LOCK, "juno_rw_write_lock", Result.WORD, List.of(RECEIVER),
                ShimFeature.THREADS);
        shim(Intrinsic.LOCK_LOCK, "juno_lock_lock", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.LOCK_TRY_LOCK, "juno_lock_try_lock", Result.WORD, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.LOCK_UNLOCK, "juno_lock_unlock", Result.NONE, List.of(RECEIVER), ShimFeature.THREADS);
        shim(Intrinsic.REENTRANT_LOCK_NEW_POLICY, "juno_reentrant_lock_new_policy", Result.WORD, List.of(arg(0)),
                ShimFeature.THREADS);
        shim(Intrinsic.SEMAPHORE_NEW_POLICY, "juno_semaphore_new_policy", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.THREADS);
        shim(Intrinsic.LOCK_LOCK_INTERRUPTIBLY, "juno_lock_lock_interruptibly", Result.NONE, List.of(RECEIVER),
                ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.LOCK_TRY_LOCK_TIMED, "juno_lock_try_lock_timed", Result.WORD,
                withReceiver(wide(0), List.of(arg(1))), ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.LATCH_AWAIT_TIMED, "juno_latch_await_timed", Result.WORD,
                withReceiver(wide(0), List.of(arg(1))), ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.SEMAPHORE_TRY_ACQUIRE_TIMED, "juno_semaphore_try_acquire_timed", Result.WORD,
                withReceiver(wide(0), List.of(arg(1))), ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
        shim(Intrinsic.CONDITION_AWAIT_TIMED, "juno_condition_await_timed", Result.WORD,
                withReceiver(wide(0), List.of(arg(1))), ShimFeature.THREADS, ShimFeature.EXCEPTIONS);
    }

    /** Atomic cells: one shim call each; the scheduler never preempts runtime code, so no monitor is needed. */
    private void registerAtomics() {
        shim(Intrinsic.ATOMIC_INT_NEW_DEFAULT, "juno_atomic_int_new_default", Result.WORD, List.of(), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_NEW, "juno_atomic_int_new", Result.WORD, List.of(arg(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_GET, "juno_atomic_int_get", Result.WORD, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_SET, "juno_atomic_int_set", Result.NONE, List.of(RECEIVER, arg(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_GET_AND_SET, "juno_atomic_int_get_and_set", Result.WORD, List.of(RECEIVER, arg(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_COMPARE_AND_SET, "juno_atomic_int_compare_and_set", Result.WORD, List.of(RECEIVER, arg(0), arg(1)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_INCREMENT_AND_GET, "juno_atomic_int_increment_and_get", Result.WORD, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_DECREMENT_AND_GET, "juno_atomic_int_decrement_and_get", Result.WORD, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_GET_AND_INCREMENT, "juno_atomic_int_get_and_increment", Result.WORD, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_GET_AND_DECREMENT, "juno_atomic_int_get_and_decrement", Result.WORD, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_ADD_AND_GET, "juno_atomic_int_add_and_get", Result.WORD, List.of(RECEIVER, arg(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_INT_GET_AND_ADD, "juno_atomic_int_get_and_add", Result.WORD, List.of(RECEIVER, arg(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_NEW_DEFAULT, "juno_atomic_long_new_default", Result.WORD, List.of(), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_NEW, "juno_atomic_long_new", Result.WORD, wide(0), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_GET, "juno_atomic_long_get", Result.WIDE, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_SET, "juno_atomic_long_set", Result.NONE, withReceiver(wide(0)),
                ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_GET_AND_SET, "juno_atomic_long_get_and_set", Result.WIDE,
                withReceiver(wide(0)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_COMPARE_AND_SET, "juno_atomic_long_compare_and_set", Result.WORD,
                withReceiver(wide(0), wide(1)), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_INCREMENT_AND_GET, "juno_atomic_long_increment_and_get", Result.WIDE, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_DECREMENT_AND_GET, "juno_atomic_long_decrement_and_get", Result.WIDE, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_GET_AND_INCREMENT, "juno_atomic_long_get_and_increment", Result.WIDE, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_GET_AND_DECREMENT, "juno_atomic_long_get_and_decrement", Result.WIDE, List.of(RECEIVER), ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_ADD_AND_GET, "juno_atomic_long_add_and_get", Result.WIDE, withReceiver(wide(0)),
                ShimFeature.ATOMICS);
        shim(Intrinsic.ATOMIC_LONG_GET_AND_ADD, "juno_atomic_long_get_and_add", Result.WIDE, withReceiver(wide(0)),
                ShimFeature.ATOMICS);
    }

    /** {@code receiver} followed by every operand in {@code groups}, each a list of words. */
    @SafeVarargs
    private List<Operand> withReceiver(List<Operand>... groups) {
        List<Operand> operands = new ArrayList<>();
        operands.add(RECEIVER);
        for (List<Operand> group : groups) {
            operands.addAll(group);
        }
        return operands;
    }

    private void registerSerial() {
        shim(Intrinsic.SERIAL_BEGIN, "juno_serial_begin", Result.NONE, List.of(arg(0)));
        shim(Intrinsic.SERIAL_AVAILABLE, "juno_serial_available", Result.WORD, List.of());
        shim(Intrinsic.SERIAL_READ, "juno_serial_read", Result.WORD, List.of());
        shim(Intrinsic.SERIAL_WRITE, "juno_serial_write", Result.NONE, List.of(arg(0)), ShimFeature.SERIAL_WRITE);
        shim(Intrinsic.SERIAL_PRINT, "juno_serial_print", Result.NONE, List.of(arg(0)));
        shim(Intrinsic.SERIAL_PRINTLN, "juno_serial_println", Result.NONE, List.of(arg(0)));
        shim(Intrinsic.SERIAL_PRINT_LONG, "juno_serial_print_long", Result.NONE, wide(0));
        shim(Intrinsic.SERIAL_PRINTLN_LONG, "juno_serial_println_long", Result.NONE, wide(0));
        shim(Intrinsic.SERIAL_PRINT_FLOAT, "juno_serial_print_float", Result.NONE, List.of(arg(0)));
        shim(Intrinsic.SERIAL_PRINTLN_FLOAT, "juno_serial_println_float", Result.NONE, List.of(arg(0)));
        shim(Intrinsic.SERIAL_PRINT_DOUBLE, "juno_serial_print_double", Result.NONE, wide(0));
        shim(Intrinsic.SERIAL_PRINTLN_DOUBLE, "juno_serial_println_double", Result.NONE, wide(0));
        shim(Intrinsic.SERIAL_PRINT_STRING, "juno_serial_print_str", Result.NONE, List.of(STRING_ARGUMENT));
        shim(Intrinsic.SERIAL_PRINTLN_STRING, "juno_serial_println_str", Result.NONE, List.of(STRING_ARGUMENT));
    }

    private void registerStrings() {
        shim(Intrinsic.STRING_VALUE_OF_INT, "juno_string_value_of_int", Result.WORD, List.of(arg(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_VALUE_OF_DOUBLE, "juno_string_value_of_double", Result.WORD, wide(0),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_LENGTH, "juno_string_length", Result.WORD, List.of(RECEIVER),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CHAR_AT, "juno_string_char_at", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_EQUALS, "juno_string_equals", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_EQUALS_NULL_SAFE, "juno_string_equals_null_safe", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_HASH_CODE, "juno_string_hash_code", Result.WORD, List.of(arg(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_BUILDER_NEW, "juno_string_builder_new", Result.WORD, List.of(arg(0)),
                ShimFeature.STRING_BUILDER);
        shim(Intrinsic.STRING_BUILDER_APPEND_CHAR, "juno_string_builder_append_char", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.STRING_BUILDER);
        shim(Intrinsic.STRING_BUILDER_APPEND_STRING, "juno_string_builder_append_string", Result.WORD,
                List.of(RECEIVER, STRING_ARGUMENT), ShimFeature.STRING_BUILDER);
        shim(Intrinsic.STRING_BUILDER_TO_STRING, "juno_string_builder_to_string", Result.WORD,
                List.of(RECEIVER), ShimFeature.STRING_BUILDER);
        shim(Intrinsic.STRING_CONCAT_MEASURE_STRING, "juno_string_concat_measure_string", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_MEASURE_INT, "juno_string_concat_measure_int", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_MEASURE_LONG, "juno_string_concat_measure_long", Result.WORD,
                List.of(RECEIVER, PADDING, new ArgumentLow(0), new ArgumentHigh(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_MEASURE_FLOAT, "juno_string_concat_measure_float", Result.WORD,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_MEASURE_DOUBLE, "juno_string_concat_measure_double", Result.WORD,
                List.of(RECEIVER, PADDING, new ArgumentLow(0), new ArgumentHigh(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_NEW_SIZED, "juno_string_concat_new_sized", Result.WORD, List.of(arg(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_STRING, "juno_string_concat_append_string", Result.NONE,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_BOOLEAN, "juno_string_concat_append_boolean", Result.NONE,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_CHAR, "juno_string_concat_append_char", Result.NONE,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_INT, "juno_string_concat_append_int", Result.NONE,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_LONG, "juno_string_concat_append_long", Result.NONE,
                List.of(RECEIVER, PADDING, new ArgumentLow(0), new ArgumentHigh(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_FLOAT, "juno_string_concat_append_float", Result.NONE,
                List.of(RECEIVER, arg(0)), ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.STRING_CONCAT_APPEND_DOUBLE, "juno_string_concat_append_double", Result.NONE,
                List.of(RECEIVER, PADDING, new ArgumentLow(0), new ArgumentHigh(0)),
                ShimFeature.RUNTIME_STRINGS);
        shim(Intrinsic.FLOAT_COMPARE, "juno_float_compare", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.FLOAT);
        shim(Intrinsic.DOUBLE_COMPARE, "juno_double_compare", Result.WORD,
                List.of(new ArgumentLow(0), new ArgumentHigh(0), new ArgumentLow(1), new ArgumentHigh(1)),
                ShimFeature.DOUBLE);
        shim(Intrinsic.FLOAT_HASH_CODE, "juno_float_hash_code", Result.WORD, List.of(arg(0)), ShimFeature.FLOAT);
        shim(Intrinsic.DOUBLE_HASH_CODE, "juno_double_hash_code", Result.WORD, wide(0), ShimFeature.DOUBLE);
    }

    /**
     * {@code java.io.InputStream}, whose calls all lower to one shared function per method: the SD card's files by
     * default, the socket alone when it is the program's only stream, or the registered-stream table of
     * {@code common/streams.cpp} when the program has a board-side stream.
     */
    private void registerInputStreams() {
        shim(Intrinsic.CLASS_GET_RESOURCE_AS_STREAM, "juno_resource_open", Result.WORD,
                List.of(literal(0)), ShimFeature.INPUT_STREAMS);
        shim(Intrinsic.INPUT_STREAM_INIT, "juno_input_stream_init", Result.NONE, List.of(RECEIVER),
                ShimFeature.INPUT_STREAMS);
        shim(Intrinsic.INPUT_STREAM_IS_OBJECT, "juno_input_stream_is_object", Result.WORD, List.of(arg(0)),
                ShimFeature.INPUT_STREAMS, ShimFeature.PROGRAM_INPUT_STREAMS);
        if (inputStreamRoute == InputStreamRoute.STREAMS) {
            shim(Intrinsic.SD_FILE_AVAILABLE, "juno_input_stream_available", Result.WORD, List.of(RECEIVER),
                    ShimFeature.INPUT_STREAMS);
            shim(Intrinsic.SD_FILE_READ, "juno_input_stream_read", Result.WORD, List.of(RECEIVER),
                    ShimFeature.INPUT_STREAMS);
            shim(Intrinsic.SD_FILE_READ_BYTES, "juno_input_stream_read_bytes", Result.WORD,
                    List.of(RECEIVER, arg(0), arg(1), arg(2)), ShimFeature.INPUT_STREAMS);
            shim(Intrinsic.SD_FILE_CLOSE, "juno_input_stream_close", Result.NONE, List.of(RECEIVER),
                    ShimFeature.INPUT_STREAMS);
            return;
        }
        shim(Intrinsic.SD_FILE_AVAILABLE, "juno_sd_file_available", Result.WORD, List.of(RECEIVER),
                ShimFeature.SD);
        shim(Intrinsic.SD_FILE_READ, "juno_sd_file_read", Result.WORD, List.of(RECEIVER), ShimFeature.SD);
        if (inputStreamRoute == InputStreamRoute.SOCKET) {
            // A socket program's shared InputStream.read goes straight to the socket; the SD runtime is left out.
            shim(Intrinsic.SD_FILE_READ_BYTES, "juno_socket_stream_read", Result.WORD,
                    List.of(RECEIVER, arg(0), arg(1), arg(2)), ShimFeature.TCP, ShimFeature.EXCEPTIONS,
                    ShimFeature.SOCKET);
        } else {
            shim(Intrinsic.SD_FILE_READ_BYTES, "juno_sd_file_read_bytes", Result.WORD,
                    List.of(RECEIVER, arg(0), arg(1), arg(2)), ShimFeature.SD);
        }
        shim(Intrinsic.SD_FILE_CLOSE, "juno_sd_file_close", Result.NONE, List.of(RECEIVER), ShimFeature.SD);
    }

    /** SD card files and {@code Properties} parsed from them. */
    private void registerStorage() {
        shim(Intrinsic.SD_BEGIN, "juno_sd_begin", Result.WORD, List.of(arg(0)), ShimFeature.SD);
        shim(Intrinsic.SD_EXISTS, "juno_sd_exists", Result.WORD, List.of(literal(0)), ShimFeature.SD);
        shim(Intrinsic.SD_CREATE_DIRECTORY, "juno_sd_create_directory", Result.WORD,
                List.of(new Parameter(0, List.of(0))), ShimFeature.SD);
        shim(Intrinsic.SD_SIZE, "juno_sd_size", Result.WORD, List.of(STRING_ARGUMENT), ShimFeature.SD);
        shim(Intrinsic.SD_OPEN, "juno_sd_open", Result.WORD, List.of(STRING_ARGUMENT), ShimFeature.SD);
        shim(Intrinsic.SD_OPEN_FILE, "juno_sd_open_file", Result.WORD,
                parameters(List.of(0, 1), 0, 1), ShimFeature.SD);
        shim(Intrinsic.SD_LIST, "juno_sd_list", Result.WORD,
                parameters(List.of(0), 0, 1, 2, 3), ShimFeature.SD);
        registerInputStreams();
        shim(Intrinsic.SD_APPEND_LINE, "juno_sd_file_append_line", Result.WORD, List.of(literal(0), arg(0)), ShimFeature.SD);
        shim(Intrinsic.SD_APPEND_TEXT, "juno_sd_file_append_text", Result.WORD, List.of(literal(0), arg(0)),
                ShimFeature.SD);
        shim(Intrinsic.SD_APPEND_FILE_TEXT, "juno_sd_file_append_file_text", Result.WORD,
                parameters(List.of(0, 1, 2), 0, 1, 2), ShimFeature.SD);
        shim(Intrinsic.SD_REMOVE, "juno_sd_remove", Result.WORD, List.of(literal(0)), ShimFeature.SD);
        shim(Intrinsic.SD_REMOVE_DIRECTORY, "juno_sd_remove_directory", Result.WORD,
                List.of(new Parameter(0, List.of(0))), ShimFeature.SD);
        shim(Intrinsic.SD_REMOVE_FILE, "juno_sd_remove_file", Result.WORD,
                parameters(List.of(0, 1), 0, 1), ShimFeature.SD);
        shim(Intrinsic.SD_TOTAL_KIB, "juno_sd_total_kib", Result.WORD, List.of(), ShimFeature.SD,
                ShimFeature.SD_CAPACITY);
        shim(Intrinsic.SD_FREE_KIB, "juno_sd_free_kib", Result.WORD, List.of(), ShimFeature.SD,
                ShimFeature.SD_CAPACITY);
        shim(Intrinsic.CAMERA_BEGIN, "juno_camera_begin", Result.WORD, List.of(), ShimFeature.CAMERA);
        shim(Intrinsic.CAMERA_CAPTURE, "juno_camera_capture", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.CAMERA);
        shim(Intrinsic.CAMERA_SET_FRAME_SIZE, "juno_camera_set_frame_size", Result.WORD, List.of(arg(0)),
                ShimFeature.CAMERA);
        shim(Intrinsic.SD_WRITE_BYTES, "juno_sd_write_bytes", Result.WORD,
                parameters(List.of(0), 0, 1, 2), ShimFeature.SD);
        registerRandomAccessFile();
        shim(Intrinsic.PROPERTIES_NEW, "juno_properties_new", Result.WORD, List.of(), ShimFeature.SD);
        shim(Intrinsic.PROPERTIES_LOAD, "juno_properties_load", Result.NONE, List.of(RECEIVER, arg(0)),
                ShimFeature.SD);
        shim(Intrinsic.PROPERTIES_GET, "juno_properties_get", Result.WORD, List.of(RECEIVER, arg(0)),
                ShimFeature.SD);
        shim(Intrinsic.PROPERTIES_GET_DEFAULT, "juno_properties_get_default", Result.WORD,
                List.of(RECEIVER, arg(0), arg(1)), ShimFeature.SD);
        shim(Intrinsic.PROPERTIES_SIZE, "juno_properties_size", Result.WORD, List.of(RECEIVER), ShimFeature.SD);
    }

    /**
     * Read-only {@code java.io.RandomAccessFile} on an SD card file; every call can raise a JDK exception. Buffer
     * reads take the array, its capacity (added by the front end, {@code -1} when unknown), offset and length.
     */
    private void registerRandomAccessFile() {
        ShimFeature[] runtime = {ShimFeature.SD, ShimFeature.EXCEPTIONS, ShimFeature.RANDOM_ACCESS_FILE};
        List<Operand> buffer = List.of(RECEIVER, arg(0), arg(1), arg(2), arg(3));
        shim(Intrinsic.RAF_OPEN, "juno_raf_open", Result.WORD, List.of(literal(0)), runtime);
        shim(Intrinsic.RAF_READ, "juno_raf_read", Result.WORD, List.of(RECEIVER), runtime);
        shim(Intrinsic.RAF_READ_BYTES, "juno_raf_read_bytes", Result.WORD, buffer, runtime);
        shim(Intrinsic.RAF_READ_FULLY, "juno_raf_read_fully", Result.NONE, buffer, runtime);
        shim(Intrinsic.RAF_SEEK, "juno_raf_seek", Result.NONE,
                List.of(RECEIVER, new ArgumentLow(0), new ArgumentHigh(0)), runtime);
        shim(Intrinsic.RAF_GET_FILE_POINTER, "juno_raf_get_file_pointer", Result.WIDE, List.of(RECEIVER), runtime);
        shim(Intrinsic.RAF_LENGTH, "juno_raf_length", Result.WIDE, List.of(RECEIVER), runtime);
        shim(Intrinsic.RAF_SKIP_BYTES, "juno_raf_skip_bytes", Result.WORD, List.of(RECEIVER, arg(0)), runtime);
        shim(Intrinsic.RAF_CLOSE, "juno_raf_close", Result.NONE, List.of(RECEIVER), runtime);
    }

    /** USB mouse, servos, LEGO Powered Up hubs, and the Wi-Fi radio. */
    private void registerPeripherals() {
        shim(Intrinsic.M5_DISPLAY_BEGIN, "juno_m5_display_begin", Result.NONE, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_WIDTH, "juno_m5_display_width", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_HEIGHT, "juno_m5_display_height", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_FILL_SCREEN, "juno_m5_display_fill_screen", Result.NONE, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_DRAW_PIXEL, "juno_m5_display_draw_pixel", Result.NONE,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_FILL_RECT, "juno_m5_display_fill_rect", Result.NONE,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_SET_CURSOR, "juno_m5_display_set_cursor", Result.NONE,
                List.of(arg(0), arg(1)), ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_SET_TEXT_COLOR, "juno_m5_display_set_text_color", Result.NONE,
                List.of(arg(0), arg(1)), ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_SET_TEXT_SIZE, "juno_m5_display_set_text_size", Result.NONE, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_PRINT_CHAR, "juno_m5_display_print_char", Result.NONE, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_PRINT_STRING, "juno_m5_display_print", Result.NONE, List.of(STRING_ARGUMENT),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_DISPLAY_PRINTLN_STRING, "juno_m5_display_println", Result.NONE, List.of(STRING_ARGUMENT),
                ShimFeature.M5_DEVICE, ShimFeature.M5_DISPLAY);
        shim(Intrinsic.M5_KEYBOARD_BEGIN, "juno_m5_keyboard_begin", Result.NONE, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_UPDATE, "juno_m5_keyboard_update", Result.NONE, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_CHANGED, "juno_m5_keyboard_is_changed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_PRESSED, "juno_m5_keyboard_is_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_KEY_PRESSED, "juno_m5_keyboard_is_key_pressed", Result.WORD, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_KEY_COUNT, "juno_m5_keyboard_key_count", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_KEY_AT, "juno_m5_keyboard_key_at", Result.WORD, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_SHIFT_PRESSED, "juno_m5_keyboard_is_shift_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_CONTROL_PRESSED, "juno_m5_keyboard_is_control_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_ALT_PRESSED, "juno_m5_keyboard_is_alt_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_FN_PRESSED, "juno_m5_keyboard_is_fn_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_KEYBOARD_IS_OPTION_PRESSED, "juno_m5_keyboard_is_option_pressed", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_KEYBOARD);
        shim(Intrinsic.M5_AUDIO_TONE, "juno_m5_audio_tone", Result.NONE, List.of(arg(0), arg(1)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_AUDIO);
        shim(Intrinsic.M5_AUDIO_PLAY, "juno_m5_audio_play", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_AUDIO);
        shim(Intrinsic.M5_AUDIO_IS_PLAYING, "juno_m5_audio_is_playing", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_AUDIO);
        shim(Intrinsic.M5_AUDIO_SET_VOLUME, "juno_m5_audio_set_volume", Result.NONE, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_AUDIO);
        shim(Intrinsic.M5_AUDIO_STOP, "juno_m5_audio_stop", Result.NONE, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_AUDIO);
        shim(Intrinsic.M5_MICROPHONE_BEGIN, "juno_m5_microphone_begin", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_MICROPHONE);
        shim(Intrinsic.M5_MICROPHONE_END, "juno_m5_microphone_end", Result.NONE, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_MICROPHONE);
        shim(Intrinsic.M5_MICROPHONE_IS_RECORDING, "juno_m5_microphone_is_recording", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_MICROPHONE);
        shim(Intrinsic.M5_MICROPHONE_RECORD, "juno_m5_microphone_record", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.M5_DEVICE, ShimFeature.M5_MICROPHONE);
        shim(Intrinsic.M5_STEREO_MICROPHONE_BEGIN, "juno_m5_stereo_microphone_begin", Result.WORD, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_STEREO_MICROPHONE);
        shim(Intrinsic.M5_STEREO_MICROPHONE_END, "juno_m5_stereo_microphone_end", Result.NONE, List.of(arg(0)),
                ShimFeature.M5_DEVICE, ShimFeature.M5_STEREO_MICROPHONE);
        shim(Intrinsic.M5_STEREO_MICROPHONE_IS_RECORDING, "juno_m5_stereo_microphone_is_recording", Result.WORD,
                List.of(arg(0)), ShimFeature.M5_DEVICE, ShimFeature.M5_STEREO_MICROPHONE);
        shim(Intrinsic.M5_STEREO_MICROPHONE_RECORD, "juno_m5_stereo_microphone_record", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.M5_DEVICE, ShimFeature.M5_STEREO_MICROPHONE);
        shim(Intrinsic.STAMP_ADD_ON_C6_BEGIN, "juno_stamp_add_on_c6_begin", Result.WORD, List.of(), ShimFeature.WIFI);
        shim(Intrinsic.M5_TOUCH_SAMPLE, "juno_m5_touch_sample", Result.WORD, List.of(), ShimFeature.M5_DEVICE,
                ShimFeature.M5_TOUCH);
        shim(Intrinsic.M5_TOUCH_X, "juno_m5_touch_x", Result.WORD, List.of(arg(0)), ShimFeature.M5_DEVICE,
                ShimFeature.M5_TOUCH);
        shim(Intrinsic.M5_TOUCH_Y, "juno_m5_touch_y", Result.WORD, List.of(arg(0)), ShimFeature.M5_DEVICE,
                ShimFeature.M5_TOUCH);
        shim(Intrinsic.M5_BATTERY_LEVEL_PERCENT, "juno_m5_battery_level_percent", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_BATTERY);
        shim(Intrinsic.M5_BATTERY_VOLTAGE_MILLIVOLTS, "juno_m5_battery_voltage_millivolts", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_BATTERY);
        shim(Intrinsic.M5_BATTERY_IS_CHARGING, "juno_m5_battery_is_charging", Result.WORD, List.of(),
                ShimFeature.M5_DEVICE, ShimFeature.M5_BATTERY);
        shim(Intrinsic.M5_RTC_NOW, "juno_m5_rtc_now", Result.WORD, List.of(), ShimFeature.M5_DEVICE,
                ShimFeature.M5_RTC, ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.M5_RTC_SET, "juno_m5_rtc_set", Result.WORD, List.of(arg(0)), ShimFeature.M5_DEVICE,
                ShimFeature.M5_RTC, ShimFeature.LOCAL_DATE_TIME);
        shim(Intrinsic.M5_INTERNAL_I2C_WRITE_REGISTER, "juno_m5_internal_i2c_write_register", Result.NONE,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.M5_DEVICE, ShimFeature.M5_INTERNAL_I2C);
        shim(Intrinsic.M5_INTERNAL_I2C_READ_REGISTER, "juno_m5_internal_i2c_read_register", Result.WORD,
                List.of(arg(0), arg(1)), ShimFeature.M5_DEVICE, ShimFeature.M5_INTERNAL_I2C);
        shim(Intrinsic.M5_INTERNAL_I2C_READ_REGISTER16, "juno_m5_internal_i2c_read_register16", Result.WORD,
                List.of(arg(0), arg(1)), ShimFeature.M5_DEVICE, ShimFeature.M5_INTERNAL_I2C);
        shim(Intrinsic.M5_INTERNAL_I2C_WRITE, "juno_m5_internal_i2c_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.M5_DEVICE, ShimFeature.M5_INTERNAL_I2C);
        shim(Intrinsic.M5_INTERNAL_I2C_READ, "juno_m5_internal_i2c_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.M5_DEVICE, ShimFeature.M5_INTERNAL_I2C);
        shim(Intrinsic.MOUSE_BEGIN, "juno_mouse_begin", Result.NONE, List.of(), ShimFeature.MOUSE);
        shim(Intrinsic.MOUSE_MOVE, "juno_mouse_move", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.MOUSE);
        shim(Intrinsic.SERVO_OF, "juno_servo_attach", Result.FIRST_ARGUMENT, List.of(arg(0)), ShimFeature.SERVO);
        shim(Intrinsic.SERVO_WRITE, "juno_servo_write", Result.NONE, List.of(RECEIVER, arg(0)), ShimFeature.SERVO);
        shim(Intrinsic.BLE_CONNECT, "juno_ble_connect", Result.WORD,
                parameters(List.of(0, 1), 0, 1, 2, 3, 4), ShimFeature.BLUETOOTH_LE);
        shim(Intrinsic.BLE_IS_CONNECTED, "juno_ble_is_connected", Result.WORD, List.of(), ShimFeature.BLUETOOTH_LE);
        shim(Intrinsic.BLE_WRITE, "juno_ble_write", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.BLUETOOTH_LE);
        shim(Intrinsic.BLE_READ, "juno_ble_read", Result.WORD, List.of(arg(0), arg(1)), ShimFeature.BLUETOOTH_LE);
        shim(Intrinsic.BLE_DISCONNECT, "juno_ble_disconnect", Result.NONE, List.of(), ShimFeature.BLUETOOTH_LE);
        shim(Intrinsic.BLE_SCAN, "juno_ble_scan", Result.WORD, List.of(arg(0)), ShimFeature.BLUETOOTH_LE,
                ShimFeature.BLUETOOTH_LE_SCAN);
        shim(Intrinsic.BLE_SCANNED_ADDRESS, "juno_ble_scanned_address", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_SCAN);
        shim(Intrinsic.BLE_SCANNED_NAME, "juno_ble_scanned_name", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_SCAN);
        shim(Intrinsic.BLE_SCANNED_RSSI, "juno_ble_scanned_rssi", Result.WORD, List.of(arg(0)),
                ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_SCAN);
        shim(Intrinsic.BLE_SCANNED_MANUFACTURER_DATA, "juno_ble_scanned_manufacturer_data", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_SCAN);
        shim(Intrinsic.BLE_ADVERTISE, "juno_ble_advertise", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_ADVERTISING);
        shim(Intrinsic.BLE_STOP_ADVERTISING, "juno_ble_stop_advertising", Result.NONE, List.of(),
                ShimFeature.BLUETOOTH_LE, ShimFeature.BLUETOOTH_LE_ADVERTISING);
        shim(Intrinsic.BLE_KEYBOARD_BEGIN, "juno_ble_keyboard_begin", Result.NONE, parameters(List.of(0), 0),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_IS_CONNECTED, "juno_ble_keyboard_is_connected", Result.WORD, List.of(),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_PRESS, "juno_ble_keyboard_press", Result.NONE, List.of(arg(0)),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_RELEASE, "juno_ble_keyboard_release", Result.NONE, List.of(arg(0)),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_RELEASE_ALL, "juno_ble_keyboard_release_all", Result.NONE, List.of(),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_WRITE, "juno_ble_keyboard_write", Result.NONE, List.of(arg(0)),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_KEYBOARD_UNPAIR, "juno_ble_keyboard_unpair", Result.NONE, List.of(),
                ShimFeature.BLUETOOTH_KEYBOARD);
        shim(Intrinsic.BLE_HID_HOST_CONNECT, "juno_ble_hid_host_connect", Result.WORD, parameters(List.of(0), 0, 1),
                ShimFeature.BLUETOOTH_HID_HOST);
        shim(Intrinsic.BLE_HID_HOST_IS_CONNECTED, "juno_ble_hid_host_is_connected", Result.WORD, List.of(),
                ShimFeature.BLUETOOTH_HID_HOST);
        shim(Intrinsic.BLE_HID_HOST_READ, "juno_ble_hid_host_read", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.BLUETOOTH_HID_HOST);
        shim(Intrinsic.BLE_HID_HOST_DISCONNECT, "juno_ble_hid_host_disconnect", Result.NONE, List.of(),
                ShimFeature.BLUETOOTH_HID_HOST);
        shim(Intrinsic.OTA_BEGIN, "juno_ota_begin", Result.WORD, List.of(arg(0)), ShimFeature.OTA);
        shim(Intrinsic.OTA_WRITE, "juno_ota_write", Result.WORD, List.of(arg(0), arg(1)), ShimFeature.OTA);
        shim(Intrinsic.OTA_END, "juno_ota_end", Result.WORD, parameters(List.of(0), 0), ShimFeature.OTA);
        shim(Intrinsic.OTA_ABORT, "juno_ota_abort", Result.NONE, List.of(), ShimFeature.OTA);
        shim(Intrinsic.OTA_IS_PENDING_VERIFY, "juno_ota_is_pending_verify", Result.WORD, List.of(), ShimFeature.OTA);
        shim(Intrinsic.OTA_CONFIRM, "juno_ota_confirm", Result.NONE, List.of(), ShimFeature.OTA);
        shim(Intrinsic.OTA_ROLLBACK, "juno_ota_rollback", Result.NONE, List.of(), ShimFeature.OTA);
        shim(Intrinsic.OTA_RUNNING_SLOT, "juno_ota_running_slot", Result.WORD, List.of(), ShimFeature.OTA);
        shim(Intrinsic.PARALLEL_BUS_BEGIN, "juno_parallel_bus_begin", Result.NONE, List.of(arg(0), arg(1)),
                ShimFeature.PARALLEL_BUS);
        shim(Intrinsic.PARALLEL_BUS_WRITE, "juno_parallel_bus_write", Result.NONE, List.of(arg(0)),
                ShimFeature.PARALLEL_BUS);
        shim(Intrinsic.PARALLEL_BUS_REPEAT16, "juno_parallel_bus_repeat16", Result.NONE, List.of(arg(0), arg(1)),
                ShimFeature.PARALLEL_BUS);
        shim(Intrinsic.IR_BEGIN_HX, "juno_ir_begin_hx", Result.NONE, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.INFRARED);
        shim(Intrinsic.IR_BEGIN_GROVE, "juno_ir_begin_grove", Result.NONE, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.INFRARED);
        shim(Intrinsic.IR_RECEIVING, "juno_ir_receiving", Result.WORD, List.of(), ShimFeature.INFRARED);
        shim(Intrinsic.IR_READ_BYTE, "juno_ir_read_byte", Result.WORD, List.of(arg(0)), ShimFeature.INFRARED);
        shim(Intrinsic.IR_WRITE_BYTE, "juno_ir_write_byte", Result.NONE, List.of(arg(0)), ShimFeature.INFRARED);
        shim(Intrinsic.IR_ECHO_BYTE, "juno_ir_echo_byte", Result.WORD, List.of(arg(0), arg(1)), ShimFeature.INFRARED);
        shim(Intrinsic.IR_MARK, "juno_ir_mark", Result.NONE, List.of(arg(0)), ShimFeature.INFRARED);
        shim(Intrinsic.IR_SPACE, "juno_ir_space", Result.NONE, List.of(arg(0)), ShimFeature.INFRARED);
        shim(Intrinsic.I2C_BEGIN, "juno_i2c_begin", Result.NONE, List.of(), ShimFeature.I2C);
        shim(Intrinsic.I2C_WRITE_REGISTER, "juno_i2c_write_register", Result.NONE,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.I2C);
        shim(Intrinsic.I2C_READ_REGISTER, "juno_i2c_read_register", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.I2C);
        shim(Intrinsic.I2C_READ_REGISTER16, "juno_i2c_read_register16", Result.WORD, List.of(arg(0), arg(1)),
                ShimFeature.I2C);
        shim(Intrinsic.I2C_WRITE, "juno_i2c_write", Result.WORD, List.of(arg(0), arg(1), arg(2)), ShimFeature.I2C);
        shim(Intrinsic.I2C_READ, "juno_i2c_read", Result.WORD, List.of(arg(0), arg(1), arg(2)), ShimFeature.I2C);
        shim(Intrinsic.I2C_BUS_BEGIN, "juno_i2c_bus_begin", Result.NONE, List.of(arg(0)), ShimFeature.I2C_BUS);
        shim(Intrinsic.I2C_BUS_WRITE_REGISTER, "juno_i2c_bus_write_register", Result.NONE,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.I2C_BUS);
        shim(Intrinsic.I2C_BUS_READ_REGISTER, "juno_i2c_bus_read_register", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.I2C_BUS);
        shim(Intrinsic.I2C_BUS_READ_REGISTER16, "juno_i2c_bus_read_register16", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.I2C_BUS);
        shim(Intrinsic.I2C_BUS_WRITE, "juno_i2c_bus_write", Result.WORD, List.of(arg(0), arg(1), arg(2), arg(3)),
                ShimFeature.I2C_BUS);
        shim(Intrinsic.I2C_BUS_READ, "juno_i2c_bus_read", Result.WORD, List.of(arg(0), arg(1), arg(2), arg(3)),
                ShimFeature.I2C_BUS);
        shim(Intrinsic.UART_BEGIN, "juno_uart_begin", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.UART);
        shim(Intrinsic.UART_BEGIN_PINS, "juno_uart_begin_pins", Result.NONE, List.of(arg(0), arg(1), arg(2), arg(3)),
                ShimFeature.UART);
        shim(Intrinsic.UART_AVAILABLE, "juno_uart_available", Result.WORD, List.of(arg(0)), ShimFeature.UART);
        shim(Intrinsic.UART_READ, "juno_uart_read", Result.WORD, List.of(arg(0)), ShimFeature.UART);
        shim(Intrinsic.UART_WRITE, "juno_uart_write", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.UART);
        shim(Intrinsic.UART_WRITE_BUFFER, "juno_uart_write_buffer", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.UART);
        shim(Intrinsic.SE050_BEGIN, "juno_se050_begin", Result.WORD, List.of(), ShimFeature.SE050);
        shim(Intrinsic.SE050_READ, "juno_se050_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.SE050);
        shim(Intrinsic.SE050_WRITE, "juno_se050_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.SE050);
        shim(Intrinsic.SE050_CLEAR, "juno_se050_clear", Result.WORD, List.of(arg(0)), ShimFeature.SE050);
        shim(Intrinsic.NVS_BEGIN, "juno_nvs_begin", Result.WORD, List.of(), ShimFeature.NVS);
        shim(Intrinsic.NVS_READ, "juno_nvs_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.NVS);
        shim(Intrinsic.NVS_WRITE, "juno_nvs_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.NVS);
        shim(Intrinsic.NVS_CLEAR, "juno_nvs_clear", Result.WORD, List.of(arg(0)), ShimFeature.NVS);
        shim(Intrinsic.EEPROM_SLOT_COUNT, "juno_eeprom_slot_count", Result.WORD, List.of(), ShimFeature.EEPROM);
        shim(Intrinsic.EEPROM_READ, "juno_eeprom_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.EEPROM);
        shim(Intrinsic.EEPROM_WRITE, "juno_eeprom_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.EEPROM);
        shim(Intrinsic.EEPROM_CLEAR, "juno_eeprom_clear", Result.WORD, List.of(arg(0)), ShimFeature.EEPROM);
        shim(Intrinsic.PICO_TZ_BEGIN, "juno_pico_tz_begin", Result.WORD, List.of(), ShimFeature.PICO_TRUSTZONE);
        shim(Intrinsic.PICO_TZ_READ, "juno_pico_tz_read", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.PICO_TRUSTZONE);
        shim(Intrinsic.PICO_TZ_WRITE, "juno_pico_tz_write", Result.WORD,
                List.of(arg(0), arg(1), arg(2)), ShimFeature.PICO_TRUSTZONE);
        shim(Intrinsic.PICO_TZ_CLEAR_ALL, "juno_pico_tz_clear_all", Result.WORD, List.of(),
                ShimFeature.PICO_TRUSTZONE);
        shim(Intrinsic.SPI_BEGIN, "juno_spi_begin", Result.NONE, List.of(), ShimFeature.SPI);
        shim(Intrinsic.SPI_TRANSFER, "juno_spi_transfer", Result.WORD, List.of(arg(0)), ShimFeature.SPI);
        shim(Intrinsic.SPI_SET_CLOCK, "juno_spi_set_clock", Result.NONE, List.of(arg(0)), ShimFeature.SPI);
        shim(Intrinsic.SPI_TRANSFER_BUFFER, "juno_spi_transfer_buffer", Result.NONE, List.of(arg(0), arg(1)),
                ShimFeature.SPI);
        shim(Intrinsic.SPI_WRITE_BUFFER, "juno_spi_write_buffer", Result.NONE, List.of(arg(0), arg(1)),
                ShimFeature.SPI);
        shim(Intrinsic.USB_HOST_BEGIN, "juno_usb_host_begin", Result.WORD, List.of(), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_IS_DEVICE_CONNECTED, "juno_usb_host_is_device_connected", Result.WORD, List.of(),
                ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_ATTACH, "juno_usb_host_attach", Result.WORD, List.of(), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_IS_ATTACHED, "juno_usb_host_is_attached", Result.WORD, List.of(), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_VENDOR_ID, "juno_usb_host_vendor_id", Result.WORD, List.of(), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_PRODUCT_ID, "juno_usb_host_product_id", Result.WORD, List.of(), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_CONFIGURATION_DESCRIPTOR, "juno_usb_host_configuration_descriptor", Result.WORD,
                List.of(arg(0), arg(1)), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_CONTROL_IN, "juno_usb_host_control_in", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5)), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_CONTROL_OUT, "juno_usb_host_control_out", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5)), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_BULK_IN, "juno_usb_host_bulk_in", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.USB_HOST);
        shim(Intrinsic.USB_HOST_BULK_OUT, "juno_usb_host_bulk_out", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.USB_HOST);
        shim(Intrinsic.WIFI_BEGIN, "juno_wifi_begin", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_BEGIN_AP, "juno_wifi_begin_ap", Result.NONE, List.of(arg(0), arg(1)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_END_AP, "juno_wifi_end_ap", Result.NONE, List.of(), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_STATUS, "juno_wifi_status", Result.WORD, List.of(), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_LOCAL_IP, "juno_wifi_local_ip", Result.NONE, List.of(arg(0)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_GATEWAY_IP, "juno_wifi_gateway_ip", Result.NONE, List.of(arg(0)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_MAC_ADDRESS, "juno_wifi_mac_address", Result.NONE, List.of(arg(0)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCAN_NETWORKS, "juno_wifi_scan_networks", Result.WORD, List.of(), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_SSID, "juno_wifi_scanned_ssid", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_RSSI, "juno_wifi_scanned_rssi", Result.WORD, List.of(arg(0)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_CHANNEL, "juno_wifi_scanned_channel", Result.WORD, List.of(arg(0)),
                ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_BAND, "juno_wifi_scanned_band", Result.WORD, List.of(arg(0)), ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_SECURITY, "juno_wifi_scanned_security", Result.WORD, List.of(arg(0)),
                ShimFeature.WIFI);
        shim(Intrinsic.WIFI_SCANNED_JOINABLE, "juno_wifi_scanned_joinable", Result.WORD, List.of(arg(0)),
                ShimFeature.WIFI);
    }

    /**
     * The requests behind the board-side {@code java.net.http} client ({@code NativeHttpRequests}): host, port, method
     * and request target as Strings, then the request headers and body, and the response buffers, or a String body.
     */
    private void registerHttpClients() {
        shim(Intrinsic.HTTPS_REQUEST_TEXT, "juno_https_request_text", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8),
                        arg(9), arg(10), arg(11), arg(12)),
                ShimFeature.HTTPS, ShimFeature.HTTPS_REQUEST_TEXT);
        shim(Intrinsic.HTTP_REQUEST_TEXT, "juno_http_request_text", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8),
                        arg(9), arg(10), arg(11), arg(12)),
                ShimFeature.HTTP, ShimFeature.HTTP_REQUEST_TEXT);
        shim(Intrinsic.HTTPS_REQUEST_TEXT_BODY, "juno_https_request_text_body", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), arg(9), arg(10)),
                ShimFeature.HTTPS, ShimFeature.HTTPS_REQUEST_TEXT_BODY);
        shim(Intrinsic.HTTP_REQUEST_TEXT_BODY, "juno_http_request_text_body", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), arg(9), arg(10)),
                ShimFeature.HTTP, ShimFeature.HTTP_REQUEST_TEXT_BODY);
        shim(Intrinsic.HTTPS_RESPONSE_OPEN, "juno_https_response_open", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), arg(9), arg(10)),
                ShimFeature.HTTPS, ShimFeature.HTTPS_RESPONSE_OPEN, ShimFeature.HTTP_RESPONSE_STREAM);
        shim(Intrinsic.HTTP_RESPONSE_OPEN, "juno_http_response_open", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5), arg(6), arg(7), arg(8), arg(9), arg(10)),
                ShimFeature.HTTP, ShimFeature.HTTP_RESPONSE_OPEN, ShimFeature.HTTP_RESPONSE_STREAM);
        shim(Intrinsic.HTTP_RESPONSE_STREAM, "juno_http_response_stream", Result.NONE, List.of(arg(0)),
                ShimFeature.HTTP_RESPONSE_STREAM, ShimFeature.INPUT_STREAMS);
        shim(Intrinsic.HTTP_SET_TIMEOUT, "juno_http_set_timeout", Result.NONE, List.of(arg(0)),
                ShimFeature.HTTP_TIMEOUT);
        shim(Intrinsic.HTTP_SET_TRUSTED_CERTIFICATE_TEXT, "juno_http_set_trusted_certificate", Result.WORD,
                List.of(arg(0), arg(1)), ShimFeature.HTTPS_TRUSTED_CERTIFICATE);
        shim(Intrinsic.HTTP_SET_SPKI_PINS, "juno_http_set_spki_pins", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3)), ShimFeature.HTTPS_SPKI_PINNING);
    }

    private void registerEmail() {
        List<Integer> smtpStrings = List.of(0, 2, 3, 4, 5, 6, 7);
        shim(Intrinsic.SMTP_SEND, "juno_smtp_send", Result.WORD,
                parameters(smtpStrings, 0, 1, 2, 3, 4, 5, 6, 7), ShimFeature.SMTP);
        shim(Intrinsic.SMTP_SEND_TLS, "juno_smtp_send_tls", Result.WORD,
                parameters(smtpStrings, 0, 1, 2, 3, 4, 5, 6, 7), ShimFeature.SMTP_TLS);
        List<Integer> pop3Strings = List.of(0, 2, 3);
        shim(Intrinsic.POP3_MESSAGE_COUNT, "juno_pop3_message_count", Result.WORD,
                parameters(pop3Strings, 0, 1, 2, 3), ShimFeature.POP3);
        shim(Intrinsic.POP3_READ_LATEST, "juno_pop3_read_latest", Result.WORD,
                parameters(pop3Strings, 0, 1, 2, 3, 4, 5, 6, 7, 8), ShimFeature.POP3);
        shim(Intrinsic.POP3_READ_SUBJECT, "juno_pop3_read_subject", Result.WORD,
                parameters(pop3Strings, 0, 1, 2, 3, 4, 5, 6), ShimFeature.POP3);
    }

    /** {@code Json}: the scanner is compiled Java; only copying a value's raw text into a runtime String is native. */
    private void registerJson() {
        shim(Intrinsic.STRING_FROM_BYTES, "juno_string_from_bytes", Result.WORD, List.of(arg(0), arg(1), arg(2)),
                ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_FROM_BYTES);
    }

    private void registerHttpServer() {
        ShimFeature[] server = {ShimFeature.HTTP_SERVER, ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_BUILDER};
        shim(Intrinsic.HTTP_SERVER_BEGIN, "juno_http_server_begin", Result.NONE, List.of(arg(0)), server);
        shim(Intrinsic.HTTP_SERVER_BEGIN_BACKLOG, "juno_http_server_begin_with_backlog", Result.NONE,
                List.of(arg(0), arg(1)), server);
        shim(Intrinsic.HTTP_SERVER_END, "juno_http_server_end", Result.NONE, List.of(), server);
        shim(Intrinsic.HTTP_SERVER_DISCONNECT, "juno_http_server_disconnect", Result.NONE, List.of(), server);
        shim(Intrinsic.HTTP_SERVER_ACCEPT, "juno_http_server_accept", Result.WORD, List.of(arg(0), arg(1)), server);
        shim(Intrinsic.HTTP_SERVER_METHOD, "juno_http_server_method", Result.WORD, List.of(), server);
        shim(Intrinsic.HTTP_SERVER_PATH, "juno_http_server_path", Result.WORD, List.of(), server);
        shim(Intrinsic.HTTP_SERVER_CONTENT_LENGTH, "juno_http_server_content_length", Result.WORD, List.of(), server);
        shim(Intrinsic.HTTP_SERVER_HEADER, "juno_http_server_header", Result.WORD, parameters(List.of(0), 0, 1, 2),
                ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_HEADERS, ShimFeature.RUNTIME_STRINGS,
                ShimFeature.STRING_BUILDER);
        // body (the second argument) may be a literal's address or a runtime pooled string's address
        // (see IntrinsicRegistry#requiresLiteralStringArgument) — both are plain null-terminated
        // const char* to the shim, so both flow the same way.
        shim(Intrinsic.HTTP_SERVER_RESPOND, "juno_http_server_respond", Result.NONE,
                List.of(arg(0), literal(0), arg(1)), server);
        shim(Intrinsic.HTTP_SERVER_RESPOND_RESOURCE, "juno_http_server_respond_resource", Result.NONE,
                List.of(arg(0), literal(0), literal(1)), ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_RESPONSE,
                ShimFeature.RUNTIME_STRINGS,
                ShimFeature.STRING_BUILDER, ShimFeature.INPUT_STREAMS, ShimFeature.SOCKET, ShimFeature.TCP);
        shim(Intrinsic.HTTP_SERVER_RESPONSE_STREAM, "juno_http_server_response_stream", Result.NONE,
                List.of(arg(0)), ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_RESPONSE, ShimFeature.RUNTIME_STRINGS,
                ShimFeature.STRING_BUILDER, ShimFeature.SOCKET);
        shim(Intrinsic.HTTP_SERVER_RESPONSE_BEGIN, "juno_http_server_response_begin", Result.NONE,
                parameters(List.of(1), 0, 1, 2), ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_RESPONSE,
                ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_BUILDER, ShimFeature.SOCKET);
        shim(Intrinsic.HTTP_SERVER_REQUEST_STREAM, "juno_http_server_request_stream", Result.NONE,
                List.of(arg(0), arg(1)), ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_REQUEST_BODY,
                ShimFeature.INPUT_STREAMS,
                ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_BUILDER);
        shim(Intrinsic.HTTP_SERVER_RESPONSE_WRITE_BYTE, "juno_http_server_response_write_byte", Result.NONE,
                List.of(arg(0)), ShimFeature.HTTP_SERVER, ShimFeature.HTTP_SERVER_RESPONSE, ShimFeature.RUNTIME_STRINGS,
                ShimFeature.STRING_BUILDER, ShimFeature.SOCKET);
        shim(Intrinsic.HTTP_SERVER_BEGIN_TLS, "juno_http_server_begin_tls", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4)), ShimFeature.HTTP_SERVER, ShimFeature.HTTPS_SERVER,
                ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_BUILDER);
        shim(Intrinsic.HTTP_SERVER_BEGIN_TLS_BACKLOG, "juno_http_server_begin_tls_with_backlog", Result.WORD,
                List.of(arg(0), arg(1), arg(2), arg(3), arg(4), arg(5)), ShimFeature.HTTP_SERVER,
                ShimFeature.HTTPS_SERVER, ShimFeature.RUNTIME_STRINGS, ShimFeature.STRING_BUILDER);
    }

    private Operand arg(int index) {
        return new Argument(index);
    }

    private Operand literal(int index) {
        return new Literal(index);
    }

    /**
     * The operands for a call whose declared parameters are {@code 0..n-1}: the {@code stringParameters} are its
     * {@code String} parameters, each passed as a literal or a runtime value; the rest are runtime values. Either every
     * string is a literal, which leaves the literals out of the runtime list, or none is, and a call that mixes the two
     * is rejected.
     */
    private List<Operand> parameters(List<Integer> stringParameters, int... declared) {
        List<Operand> operands = new ArrayList<>(declared.length);
        for (int parameter : declared) {
            operands.add(new Parameter(parameter, stringParameters));
        }
        return List.copyOf(operands);
    }

    private Operand immediate(int value) {
        return new Immediate(value);
    }

    /** A {@code long}/{@code double} argument's two words, low first. */
    private List<Operand> wide(int index) {
        return List.of(new ArgumentLow(index), new ArgumentHigh(index));
    }

    private void shim(Intrinsic intrinsic, String function, Result result, List<Operand> operands,
                      ShimFeature... required) {
        ShimCall shimCall = new ShimCall(function, result, operands,
                required.length == 0 ? Set.of() : EnumSet.of(required[0], required));
        lowerings.put(intrinsic, (output, frame, call) -> emitShimCall(output, frame, call, shimCall));
    }

    private void emitShimCall(StringBuilder output, FrameLayout frame, IrInstruction.IntrinsicCall call,
                              ShimCall shimCall) {
        features.addAll(shimCall.features());
        List<WordSource> words = new ArrayList<>(shimCall.operands().size());
        for (Operand operand : shimCall.operands()) {
            words.add(operand.resolve(call));
        }
        lockBracket.enter(output, call.intrinsic());
        emitCall(output, frame, shimCall.function(), words, call.intrinsic().runsOnAnyCore());
        switch (shimCall.result()) {
            case NONE -> { }
            case WORD -> call.target().ifPresent(value -> target.storeResult(output, frame, value));
            case WIDE -> call.target().ifPresent(value -> target.storeWideResult(output, frame, value));
            case FIRST_ARGUMENT -> call.target().ifPresent(
                    value -> target.copy(output, frame, call.arguments().get(0), value));
        }
        lockBracket.exit(output, call.intrinsic());
    }

    /**
     * Every {@code java.lang.Math} overload is a plain shim call whose argument words follow each
     * argument's IR type: one word for {@code int}/{@code float}, a low/high pair for
     * {@code long}/{@code double} — padded to an even word, as AAPCS aligns 64-bit arguments. The shims are pure
     * functions of their arguments (no allocation, no shared state; an invalid argument panics), so they take no
     * runtime lock: locking each one made the float-heavy code of a program that uses threads about three times slower.
     */
    private void emitMathCall(StringBuilder output, FrameLayout frame, IrInstruction.IntrinsicCall call) {
        usedMath.add(call.intrinsic());
        List<WordSource> words = new ArrayList<>();
        for (Value argument : call.arguments()) {
            if (argument.type().isWide()) {
                if (words.size() % 2 != 0) {
                    words.add(new WordSource.Padding());
                }
                words.add(new WordSource.FromValueLow(argument));
                words.add(new WordSource.FromValueHigh(argument));
            } else {
                words.add(new WordSource.FromValue(argument));
            }
        }
        emitCall(output, frame, mathRuntime.symbol(call.intrinsic()), words, false);
        call.target().ifPresent(value -> storeTypedResult(output, frame, value));
    }

    /**
     * Every {@code java.math} intrinsic is a plain shim call named after the intrinsic: the receiver (if any) and
     * each argument in order, a {@code long}/{@code double} as a low/high pair padded to an even word as AAPCS
     * requires, and a one- or two-word result. Handles and {@code RoundingMode} ordinals are single words.
     */
    private void emitBigNumberCall(StringBuilder output, FrameLayout frame, IrInstruction.IntrinsicCall call) {
        features.add(ShimFeature.BIG_NUMBERS);
        features.add(ShimFeature.EXCEPTIONS);
        if (call.intrinsic() == Intrinsic.BIG_DECIMAL_VALUE_OF_DOUBLE) {
            features.add(ShimFeature.BIG_DECIMAL_DOUBLE);
            features.add(ShimFeature.RUNTIME_STRINGS);
        }
        List<WordSource> words = new ArrayList<>();
        call.receiver().ifPresent(receiver -> words.add(new WordSource.FromValue(receiver)));
        for (Value argument : call.arguments()) {
            if (argument.type().isWide()) {
                if (words.size() % 2 != 0) {
                    words.add(new WordSource.Padding());
                }
                words.add(new WordSource.FromValueLow(argument));
                words.add(new WordSource.FromValueHigh(argument));
            } else {
                words.add(new WordSource.FromValue(argument));
            }
        }
        lockBracket.enter(output);
        emitCall(output, frame, bigNumberMethods.shimSymbol(call.intrinsic()), words, false);
        call.target().ifPresent(value -> storeTypedResult(output, frame, value));
        lockBracket.exit(output);
    }

    /** A shim call, through the native-call dispatcher unless it {@code runsOnAnyCore} or there is none. */
    private void emitCall(StringBuilder output, FrameLayout frame, String function, List<WordSource> words,
                          boolean runsOnAnyCore) {
        if (nativeDispatcher.isPresent() && !runsOnAnyCore) {
            target.emitShimCallThrough(output, frame, nativeDispatcher.get(), function, words);
        } else {
            target.emitShimCall(output, frame, function, words);
        }
    }

    private void storeTypedResult(StringBuilder output, FrameLayout frame, Value value) {
        if (value.type().isWide()) {
            target.storeWideResult(output, frame, value);
        } else {
            target.storeResult(output, frame, value);
        }
    }
}
