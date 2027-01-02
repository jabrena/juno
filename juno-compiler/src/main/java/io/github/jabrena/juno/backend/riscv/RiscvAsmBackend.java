package io.github.jabrena.juno.backend.riscv;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.AsmBackend;
import io.github.jabrena.juno.backend.CompareFusion;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.GeneratedCode;
import io.github.jabrena.juno.backend.IntrinsicLowering;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.backend.WordSource;
import io.github.jabrena.juno.backend.runtime.InputStreamRoute;
import io.github.jabrena.juno.backend.runtime.RuntimeEntryPoints;
import io.github.jabrena.juno.backend.runtime.RuntimeShim;
import io.github.jabrena.juno.backend.runtime.core.CoreRuntimes;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;
import io.github.jabrena.juno.backend.thumb2.Thumb2AsmBackend;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.Intrinsic;
import io.github.jabrena.juno.ir.IrBasicBlock;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.IrMethod;
import io.github.jabrena.juno.ir.IrProgram;
import io.github.jabrena.juno.ir.IrTerminator;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.Descriptor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.A;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.B;
import static io.github.jabrena.juno.backend.riscv.RiscvEmitter.WORD;

/**
 * Emits GNU RV32 assembly (the CoreP4X's ESP32-P4) straight from Juno IR, with the storage model of
 * {@link Thumb2AsmBackend}: every IR value and JVM local lives in a fixed stack slot (see {@link FrameLayout#packed})
 * and registers are only scratch within one instruction. The C++ runtime shim is the same one Thumb-2 links against
 * ({@link RuntimeShim}): its code is plain C++ the ESP32 toolchain compiles as is.
 *
 * <h2>Calling convention</h2>
 * A frame holds, from {@code sp} up, the stack arguments of its calls, its slots and the saved {@code ra}, and is
 * 16-byte aligned. Runtime functions are called through the core's {@code ilp32f} ABI and generated functions with
 * every argument word in {@code a0}-{@code a7} and then on the stack (see {@link RiscvEmitter}). Both return in
 * {@code a0}, or {@code a0}/{@code a1} for two words, except that a C function returns a {@code float} in {@code fa0}.
 *
 * <h2>Threads</h2>
 * Juno threads are FreeRTOS tasks (see {@code ThreadRuntime#esp32Port}). They are preempted at safepoints, as on the
 * other ESP32 boards: once its time slice is over a thread hands the CPU over on its next loop backedge
 * ({@code juno_thread_backedge}) or method entry ({@code juno_thread_safepoint}). No register holds a value across
 * those calls, so nothing but the stack needs saving.
 *
 * @since 0.3.0
 */
public final class RiscvAsmBackend implements AsmBackend {
    /**
     * Bytes of stack the entry point zeroes below its frame before anything else runs, so stale pointer-shaped bytes
     * from a previous run are not mistaken for live references by the conservative collector (see
     * {@link Thumb2AsmBackend}).
     */
    private static final int STACK_ZERO_BYTES = 4096;
    /** The saved return address, at the top of every frame. */
    private static final int RETURN_ADDRESS_BYTES = WORD;
    private static final int STACK_ALIGNMENT = 16;

    private final CoreRuntimes coreRuntimes = new CoreRuntimes();
    private final RuntimeEntryPoints runtimeEntryPoints = new RuntimeEntryPoints();

    private final Map<MethodRef, String> functionLabels = new LinkedHashMap<>();
    private final Set<ShimFeature> features = EnumSet.noneOf(ShimFeature.class);
    private final Set<Intrinsic> usedMath = EnumSet.noneOf(Intrinsic.class);
    private final List<String> clinitLabels = new ArrayList<>();
    private final boolean gcLoggingEnabled;
    private final Board board;
    private final ResolvedRuntimeConfig runtimeConfig;
    private boolean usesThreads;
    private InputStreamRoute inputStreamRoute;
    private boolean usesWatchdog;
    private MethodRef entryPoint;
    private ProgramLayout layout;
    private RiscvEmitter riscv;
    private RiscvIntArithmeticLowering ints;
    private RiscvMemoryLowering memory;
    private RiscvWideArithmeticLowering wides;
    private RiscvLambdaLowering lambdas;
    private IntrinsicLowering intrinsics;

    /**
     * @param board a RISC-V board; its core selects the shim's core glue
     * @param runtimeConfig the arena capacity of the generated runtime shim
     */
    // entryPoint, layout, riscv and the lowering helpers are per-program state that generate() assigns before any use.
    @SuppressWarnings("NullAway.Init")
    public RiscvAsmBackend(boolean gcLoggingEnabled, Board board, ResolvedRuntimeConfig runtimeConfig) {
        if (board.core().architecture() != Architecture.RISCV32) {
            throw new IllegalArgumentException(board.displayName() + " is not a RISC-V board");
        }
        this.gcLoggingEnabled = gcLoggingEnabled;
        this.board = board;
        this.runtimeConfig = runtimeConfig;
    }

    @Override
    public GeneratedCode generate(IrProgram program) {
        usesThreads = runtimeEntryPoints.usesThreads(program);
        inputStreamRoute = runtimeEntryPoints.inputStreamRoute(program);
        usesWatchdog = program.watchdogTimeoutMillis().isPresent();
        entryPoint = program.entryPoint();
        for (int index = 0; index < program.methods().size(); index++) {
            MethodRef reference = program.methods().get(index).reference();
            String label = reference.equals(entryPoint) ? "juno_" + simpleName(reference) + "_asm"
                    : RuntimeEntryPoints.SYMBOLS.getOrDefault(reference, "juno_fn" + index);
            functionLabels.put(reference, label);
        }
        // In dependency order, as a JVM's first-use initialization runs them (see IrProgram#staticInitializerOrder).
        for (MethodRef initializer : program.staticInitializerOrder()) {
            clinitLabels.add(Objects.requireNonNull(functionLabels.get(initializer)));
        }
        layout = new ProgramLayout(program);
        riscv = new RiscvEmitter(layout.stringLiteralSymbols());
        CoreRuntime coreRuntime = coreRuntimes.of(board.core());
        int carrierCount = runtimeConfig.carrierCount();
        boolean dualCarrier = usesThreads && carrierCount > 1;
        ints = new RiscvIntArithmeticLowering(riscv);
        memory = new RiscvMemoryLowering(riscv, layout,
                new RiscvCarrierAccess(riscv, dualCarrier, coreRuntime.memoryBarrierInstruction()));
        wides = new RiscvWideArithmeticLowering(riscv, features);
        lambdas = new RiscvLambdaLowering(riscv, layout, memory, functionLabels);
        intrinsics = new IntrinsicLowering(new RiscvIntrinsicTarget(riscv,
                dualCarrier ? coreRuntime.memoryBarrierInstruction() : ""),
                coreRuntime, board, board.onboardSdChipSelect(),
                features, usedMath, usesThreads, inputStreamRoute, carrierCount);

        StringBuilder text = new StringBuilder();
        for (IrMethod method : program.methods()) {
            emitMethod(text, method);
        }
        StringBuilder output = new StringBuilder();
        output.append("# Generated by Juno's RISC-V assembly backend. Do not edit.\n")
                .append("# Author: Juan Antonio Brena Moral\n")
                .append("# Entry point: ").append(program.entryPoint().displayName()).append('\n');
        layout.emitDataSections(output, ProgramLayout.DataDirectives.RISCV32);
        output.append(text);
        String runtimeShim = new RuntimeShim(coreRuntime, runtimeConfig, gcLoggingEnabled, features, usedMath,
                layout.throwableClasses(), program.watchdogTimeoutMillis()).generate();
        return new GeneratedCode(output.toString(), runtimeShim, Objects.requireNonNull(functionLabels.get(entryPoint)));
    }

    private String simpleName(MethodRef method) {
        String owner = method.owner();
        return owner.substring(owner.lastIndexOf('/') + 1);
    }

    /**
     * Emits {@code method}, first with no outgoing stack-argument area; only when one of its calls turns out to pass
     * words on the stack is it emitted again with that area reserved below its slots, the label counter rewound so
     * the second text numbers its labels exactly as the first would have.
     */
    private void emitMethod(StringBuilder output, IrMethod method) {
        int labels = riscv.labelMark();
        StringBuilder text = new StringBuilder();
        emitMethod(text, method, 0);
        int stackArgumentBytes = riscv.stackArgumentBytes();
        if (stackArgumentBytes > 0) {
            riscv.rewindLabels(labels);
            text.setLength(0);
            emitMethod(text, method, roundUp(stackArgumentBytes, STACK_ALIGNMENT));
        }
        output.append(text);
    }

    private void emitMethod(StringBuilder output, IrMethod method, int outgoingBytes) {
        String label = Objects.requireNonNull(functionLabels.get(method.reference()));
        boolean isEntryPoint = method.reference().equals(entryPoint);
        FrameLayout frame = FrameLayout.packed(method);
        riscv.beginFrame(outgoingBytes);
        int frameBytes = roundUp(outgoingBytes + frame.frameSize() + RETURN_ADDRESS_BYTES, STACK_ALIGNMENT);
        // Each function in its own section, as gcc's -ffunction-sections does.
        output.append('\n')
                .append("    .section .text.").append(label).append(",\"ax\",@progbits\n")
                .append("    .balign 4\n");
        if (isEntryPoint || RuntimeEntryPoints.SYMBOLS.containsValue(label)) {
            output.append("    .global ").append(label).append('\n');
        }
        output.append("    .type ").append(label).append(", @function\n")
                .append(label).append(":\n");
        emitFrameMove(output, -frameBytes);
        riscv.storeFrameWord(output, "ra", frameBytes - RETURN_ADDRESS_BYTES);
        if (isEntryPoint) {
            // Uses only temporaries, so the incoming arguments in a0-a7 survive it for the spill below.
            emitEntryPrologue(output, frame, frameBytes, outgoingBytes);
            if (usesWatchdog) {
                riscv.call(output, "juno_watchdog_begin");
            }
        }
        emitParameterSpill(output, frame, method, frameBytes);
        if (usesThreads && !isEntryPoint) {
            // A safepoint: every value is in its slot, so another thread may run here once this one's time slice is
            // over. With the backedges this bounds how long a thread runs unpreempted, loop-free recursion included.
            emitArmedSafepoint(output, "juno_thread_safepoint");
        }
        if (isEntryPoint) {
            for (String clinitLabel : clinitLabels) {
                riscv.call(output, clinitLabel);
                emitEscapeCheck(output);
            }
        }
        CompareFusion fusion = new CompareFusion(method);
        for (IrBasicBlock block : method.blocks()) {
            output.append(blockLabel(label, block.start())).append(":\n");
            IrInstruction.Compare fused = fusion.fusedCompare(block);
            List<IrInstruction> instructions = fused == null ? block.instructions()
                    : block.instructions().subList(0, block.instructions().size() - 1);
            for (IrInstruction instruction : instructions) {
                emitInstruction(output, frame, instruction);
            }
            emitTerminator(output, frame, frameBytes, label, block, fused, isEntryPoint);
        }
        output.append("    .size ").append(label).append(", .-").append(label).append('\n');
    }

    /**
     * Records the stack top the conservative collector scans up to (the caller's stack pointer, right above this
     * frame), then zeroes {@link #STACK_ZERO_BYTES} below the frame and the frame's own slots.
     */
    private void emitEntryPrologue(StringBuilder output, FrameLayout frame, int frameBytes, int outgoingBytes) {
        riscv.loadAddress(output, A, "juno_gc_stack_top");
        emitStackAddress(output, B, frameBytes);
        riscv.storeWordAt(output, B, A, 0);
        emitStackAddress(output, A, -STACK_ZERO_BYTES);
        output.append("    mv t1, sp\n");
        emitZeroLoop(output, ".LjunoZeroStack");
        if (frame.frameSize() > 0) {
            output.append("    mv t0, sp\n");
            emitStackAddress(output, B, outgoingBytes + frame.frameSize());
            emitZeroLoop(output, ".LjunoZeroFrame");
        }
    }

    /** {@code sp += bytes}. */
    private void emitFrameMove(StringBuilder output, int bytes) {
        if (bytes >= -RiscvEmitter.MAX_OFFSET - 1 && bytes <= RiscvEmitter.MAX_OFFSET) {
            output.append("    addi sp, sp, ").append(bytes).append('\n');
        } else {
            riscv.loadImmediate(output, A, bytes);
            output.append("    add sp, sp, t0\n");
        }
    }

    /** {@code register = sp + offset}. */
    private void emitStackAddress(StringBuilder output, String register, int offset) {
        riscv.loadImmediate(output, register, offset);
        output.append("    add ").append(register).append(", ").append(register).append(", sp\n");
    }

    /** Stores zero to every word from {@code t0} up to, not including, {@code t1}. */
    private void emitZeroLoop(StringBuilder output, String prefix) {
        String loop = riscv.newLabel(prefix);
        String done = riscv.newLabel(prefix + "Done");
        output.append(loop).append(":\n")
                .append("    bgeu t0, t1, ").append(done).append('\n')
                .append("    sw zero, 0(t0)\n")
                .append("    addi t0, t0, 4\n")
                .append("    j ").append(loop).append('\n')
                .append(done).append(":\n");
    }

    /**
     * Copies the incoming argument words this method reads (JVMS 2.6.1 slot order) into their local slots: words 0-7
     * from {@code a0}-{@code a7}, the rest from the caller's outgoing area, right above this frame. Argument words and
     * local slots count alike, so slot {@code n}'s first word is argument word {@code n}.
     */
    private void emitParameterSpill(StringBuilder output, FrameLayout frame, IrMethod method, int frameBytes) {
        Set<Integer> readLocals = method.blocks().stream()
                .flatMap(block -> block.instructions().stream())
                .filter(IrInstruction.LoadLocal.class::isInstance)
                .map(instruction -> ((IrInstruction.LoadLocal) instruction).local())
                .collect(Collectors.toSet());
        List<String> types = new ArrayList<>();
        if (!method.isStatic()) {
            types.add("L");
        }
        types.addAll(Descriptor.parse(method.reference().descriptor()).parameters());
        int slot = 0;
        for (String type : types) {
            int words = Descriptor.isLong(type) || Descriptor.isDouble(type) ? 2 : 1;
            if (readLocals.contains(slot)) {
                for (int index = 0; index < words; index++) {
                    emitArgumentSpill(output, slot + index, frame.localOffset(slot) + index * WORD, frameBytes);
                }
            }
            slot += words;
        }
    }

    private void emitArgumentSpill(StringBuilder output, int argument, int offset, int frameBytes) {
        if (argument < RiscvEmitter.REGISTER_ARGUMENT_WORDS) {
            riscv.storeSlot(output, RiscvEmitter.argumentRegister(argument), offset);
        } else {
            riscv.loadFrameWord(output, B, frameBytes + (argument - RiscvEmitter.REGISTER_ARGUMENT_WORDS) * WORD);
            riscv.storeSlot(output, B, offset);
        }
    }

    private void emitInstruction(StringBuilder output, FrameLayout frame, IrInstruction instruction) {
        switch (instruction) {
            case IrInstruction.Const constant -> {
                if (frame.constant(constant.target()) == null) {
                    riscv.loadImmediate(output, A, constant.value());
                    riscv.store(output, frame, A, constant.target());
                }
            }
            case IrInstruction.StringConst constant -> {
                riscv.loadStringAddress(output, A, constant.value());
                riscv.store(output, frame, A, constant.target());
            }
            case IrInstruction.LoadLocal load -> {
                riscv.loadSlot(output, A, frame.localOffset(load.local()));
                if (load.target().type().isWide()) {
                    riscv.loadSlot(output, "t1", frame.localOffset(load.local()) + WORD);
                    riscv.store64(output, frame, A, "t1", load.target());
                } else {
                    riscv.store(output, frame, A, load.target());
                }
            }
            case IrInstruction.StoreLocal store -> {
                if (store.value().type().isWide()) {
                    riscv.load64(output, frame, A, "t1", store.value());
                    riscv.storeSlot(output, A, frame.localOffset(store.local()));
                    riscv.storeSlot(output, "t1", frame.localOffset(store.local()) + WORD);
                } else {
                    riscv.load(output, frame, A, store.value());
                    riscv.storeSlot(output, A, frame.localOffset(store.local()));
                }
            }
            case IrInstruction.Binary binary -> ints.emitBinary(output, frame, binary);
            case IrInstruction.Unary unary -> ints.emitUnary(output, frame, unary);
            case IrInstruction.Compare compare -> ints.emitCompare(output, frame, compare);
            case IrInstruction.Call call -> emitResolvedCall(output, frame, call.method(), call.arguments(),
                    call.target());
            case IrInstruction.InterfaceCall call -> emitInterfaceCall(output, frame, call);
            case IrInstruction.LambdaCreate lambda -> lambdas.emitCreate(output, frame, lambda);
            case IrInstruction.LambdaCall call -> lambdas.emitCall(output, frame, call);
            case IrInstruction.IntrinsicCall call -> intrinsics.emit(output, frame, call);
            case IrInstruction.NewObject object -> memory.emitNewObject(output, frame, object);
            case IrInstruction.LoadField load -> memory.emitLoadField(output, frame, load);
            case IrInstruction.StoreField store -> memory.emitStoreField(output, frame, store);
            case IrInstruction.LoadStatic load -> memory.emitLoadStatic(output, frame, load);
            case IrInstruction.StoreStatic store -> memory.emitStoreStatic(output, frame, store);
            case IrInstruction.IntArrayConst array -> memory.emitIntArrayConst(output, frame, array);
            case IrInstruction.ConstantTableRef table -> memory.emitConstantTableRef(output, frame, table);
            case IrInstruction.NewArray newArray -> memory.emitNewArray(output, frame, newArray);
            case IrInstruction.DynamicNewArray newArray -> memory.emitDynamicNewArray(output, frame, newArray);
            case IrInstruction.NewMultiArray array -> memory.emitNewMultiArray(output, frame, array);
            case IrInstruction.ArrayLoad load -> memory.emitArrayLoad(output, frame, load);
            case IrInstruction.ArrayStore store -> memory.emitArrayStore(output, frame, store);
            case IrInstruction.BoundsCheck check -> memory.emitBoundsCheck(output, frame, check);
            case IrInstruction.ArrayBoundsCheck check -> memory.emitArrayBoundsCheck(output, frame, check);
            case IrInstruction.ArrayLength length -> memory.emitArrayLength(output, frame, length);
            case IrInstruction.Panic ignored -> riscv.call(output, "juno_panic");
            case IrInstruction.NullCheck check -> {
                String nonNull = riscv.newLabel(".LnonNull");
                riscv.load(output, frame, A, check.value());
                output.append("    bnez t0, ").append(nonNull).append('\n');
                riscv.call(output, "juno_panic");
                output.append(nonNull).append(":\n");
            }
            case IrInstruction.InstanceOf check -> memory.emitInstanceOf(output, frame, check);
            default -> wides.emit(output, frame, instruction);
        }
    }

    private void emitResolvedCall(StringBuilder output, FrameLayout frame, MethodRef method, List<Value> arguments,
                                  Optional<Value> target) {
        String label = functionLabels.get(method);
        if (label == null) {
            throw Architecture.RISCV32.unsupported("call to unresolved method " + method.displayName());
        }
        riscv.emitJavaCall(output, frame, label, riscv.javaWords(WordSource.argumentWords(arguments)));
        target.ifPresent(value -> {
            if (value.type().isWide()) {
                riscv.store64(output, frame, "a0", "a1", value);
            } else {
                riscv.store(output, frame, "a0", value);
            }
        });
    }

    /** Dispatches on the receiver's type id to each possible target, panicking when none matches. */
    private void emitInterfaceCall(StringBuilder output, FrameLayout frame, IrInstruction.InterfaceCall call) {
        String done = riscv.newLabel(".LinterfaceDone");
        for (var target : call.targets()) {
            String next = riscv.newLabel(".LinterfaceNext");
            String matches = riscv.newLabel(".LinterfaceMatch");
            riscv.load(output, frame, A, call.arguments().getFirst());
            riscv.loadWordAt(output, A, A, 0);
            riscv.loadImmediate(output, "t1", target.typeId());
            output.append("    beq t0, t1, ").append(matches).append('\n')
                    .append("    j ").append(next).append('\n')
                    .append(matches).append(":\n");
            if (target.isLambda()) {
                lambdas.emitCall(output, frame, new IrInstruction.LambdaCall(call.target(),
                        Objects.requireNonNull(target.lambda()), call.arguments()));
            } else {
                emitResolvedCall(output, frame, target.method(), call.arguments(), call.target());
            }
            output.append("    j ").append(done).append('\n')
                    .append(next).append(":\n");
        }
        riscv.call(output, "juno_panic");
        output.append(done).append(":\n");
    }

    private void emitTerminator(StringBuilder output, FrameLayout frame, int frameBytes, String label,
                                IrBasicBlock block, IrInstruction.@Nullable Compare fused, boolean isEntryPoint) {
        switch (block.terminator()) {
            case IrTerminator.Jump jump -> {
                emitYieldIfBackedge(output, block.start(), jump.target());
                output.append("    j ").append(blockLabel(label, jump.target())).append('\n');
            }
            case IrTerminator.Branch branch -> {
                emitYieldIfBackedge(output, block.start(), Math.min(branch.trueTarget(), branch.falseTarget()));
                // Conditional branches reach only 4 KiB: hop locally, jump far.
                String falseLabel = riscv.newLabel(".Lbranchfalse");
                if (fused != null) {
                    ints.emitBranchUnless(output, frame, fused.condition(), fused.left(), fused.right(), falseLabel);
                } else {
                    riscv.load(output, frame, A, branch.condition());
                    output.append("    beqz t0, ").append(falseLabel).append('\n');
                }
                output.append("    j ").append(blockLabel(label, branch.trueTarget())).append('\n')
                        .append(falseLabel).append(":\n")
                        .append("    j ").append(blockLabel(label, branch.falseTarget())).append('\n');
            }
            case IrTerminator.Return returned -> {
                if (isEntryPoint) {
                    emitMainExit(output);
                }
                returned.value().ifPresent(value -> {
                    if (value.type().isWide()) {
                        riscv.load64(output, frame, "a0", "a1", value);
                    } else {
                        riscv.load(output, frame, "a0", value);
                    }
                });
                riscv.loadFrameWord(output, "ra", frameBytes - RETURN_ADDRESS_BYTES);
                emitFrameMove(output, frameBytes);
                output.append("    ret\n");
            }
            case IrTerminator.Switch switched -> {
                int earliest = switched.defaultTarget();
                for (int target : switched.targets()) {
                    earliest = Math.min(earliest, target);
                }
                emitYieldIfBackedge(output, block.start(), earliest);
                for (int index = 0; index < switched.keys().size(); index++) {
                    String next = riscv.newLabel(".Lswitchnext");
                    riscv.load(output, frame, A, switched.selector());
                    riscv.loadImmediate(output, "t1", switched.keys().get(index));
                    output.append("    bne t0, t1, ").append(next).append('\n')
                            .append("    j ").append(blockLabel(label, switched.targets().get(index))).append('\n')
                            .append(next).append(":\n");
                }
                output.append("    j ").append(blockLabel(label, switched.defaultTarget())).append('\n');
            }
        }
    }

    private String blockLabel(String label, int block) {
        return ".L" + label + "block" + block;
    }

    /**
     * Lets FreeRTOS run other tasks from loop backedges, through the core's {@code yield()} at most once a millisecond
     * ({@code juno_backedge_yield}), and with Juno threads hands the CPU to the next one once this thread's time slice
     * is over. A terminator polls once, however many of its targets lie behind it.
     */
    private void emitYieldIfBackedge(StringBuilder output, int blockStart, int earliestTarget) {
        if (earliestTarget <= blockStart) {
            if (usesWatchdog && usesThreads) {
                riscv.call(output, "juno_watchdog_refresh");
            }
            if (usesThreads) {
                emitArmedBackedge(output);
            } else {
                riscv.call(output, "juno_backedge_yield");
            }
        }
    }

    /**
     * A backedge with threads: the thread safepoint while armed, otherwise the same once-a-millisecond FreeRTOS yield
     * a program without threads makes, so main alone runs as it would have had it never started a thread.
     */
    private void emitArmedBackedge(StringBuilder output) {
        String armed = riscv.newLabel(".Lsafepointarmed");
        String done = riscv.newLabel(".Lsafepointdone");
        riscv.loadAddress(output, A, "juno_safepoint_armed");
        output.append("    lw t0, 0(t0)\n")
                .append("    bnez t0, ").append(armed).append('\n');
        riscv.call(output, "juno_backedge_yield");
        output.append("    j ").append(done).append('\n')
                .append(armed).append(":\n");
        riscv.call(output, "juno_thread_backedge");
        output.append(done).append(":\n");
    }

    /**
     * Calls a thread safepoint only while the runtime arms it ({@code juno_safepoint_armed}: another thread lives or
     * a collection stops the world). A call on every method entry and backedge would slow CPU-bound code
     * down for the whole run of a program that once started a thread; the poll is a load and a branch on
     * {@code t0}, which any call here clobbers anyway.
     */
    private void emitArmedSafepoint(StringBuilder output, String safepoint) {
        String skip = riscv.newLabel(".Lsafepointskip");
        riscv.loadAddress(output, A, "juno_safepoint_armed");
        output.append("    lw t0, 0(t0)\n")
                .append("    beqz t0, ").append(skip).append('\n');
        riscv.call(output, safepoint);
        output.append(skip).append(":\n");
    }

    /**
     * Where {@code main} returns: report an exception nobody caught, then, as the JVM does, let every other non-daemon
     * thread finish before the program ends.
     */
    private void emitMainExit(StringBuilder output) {
        emitEscapeCheck(output);
        if (usesThreads) {
            features.add(ShimFeature.THREADS);
            riscv.call(output, "juno_thread_main_exit");
        }
    }

    private void emitEscapeCheck(StringBuilder output) {
        if (!layout.throwableClasses().isEmpty()) {
            features.add(ShimFeature.EXCEPTIONS);
            riscv.call(output, "juno_throw_check_escape");
        }
    }

    private static int roundUp(int value, int alignment) {
        return (value + alignment - 1) / alignment * alignment;
    }
}
