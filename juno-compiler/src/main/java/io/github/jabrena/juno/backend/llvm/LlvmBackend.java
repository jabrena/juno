package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.AsmBackend;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.GeneratedCode;
import io.github.jabrena.juno.backend.IntrinsicLowering;
import io.github.jabrena.juno.backend.ProgramLayout;
import io.github.jabrena.juno.backend.runtime.AvrRuntimeShim;
import io.github.jabrena.juno.backend.runtime.InputStreamRoute;
import io.github.jabrena.juno.backend.runtime.RuntimeEntryPoints;
import io.github.jabrena.juno.backend.runtime.RuntimeShim;
import io.github.jabrena.juno.backend.runtime.core.CoreRuntimes;
import io.github.jabrena.juno.backend.runtime.spi.CoreRuntime;
import io.github.jabrena.juno.backend.runtime.spi.ShimFeature;
import io.github.jabrena.juno.board.Architecture;
import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.Intrinsic;
import io.github.jabrena.juno.ir.InterfaceTarget;
import io.github.jabrena.juno.ir.IrBasicBlock;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.IrMethod;
import io.github.jabrena.juno.ir.IrProgram;
import io.github.jabrena.juno.ir.IrTerminator;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.Descriptor;
import io.github.jabrena.juno.linker.LambdaSite;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Generates code through LLVM: Juno IR becomes one textual LLVM IR module, an external {@link LlvmToolchain} turns it into GNU
 * assembly, and the program layout's data sections and the usual runtime shim follow unchanged, so arduino-cli builds
 * the sketch exactly as it builds the assembly backends' output.
 *
 * <h2>Scope</h2>
 * This backend targets the 32-bit Xtensa and Thumb-2 cores, and lowers {@code int}, {@code long}, {@code float} and
 * {@code double} programs: arithmetic, comparisons, conversions, branches and {@code switch}, static calls, objects,
 * fields, statics, arrays (multi-dimensional ones included), {@code instanceof}, interface and virtual calls, lambdas
 * and method references, the intrinsic table, threads on one or two carriers and the {@code @Watchdog} task
 * watchdog, started on entry to {@code main} and fed on every loop backedge, as in {@code XtensaAsmBackend}.
 *
 * <h2>Garbage collection</h2>
 * The conservative collector scans the stack, not registers, and LLVM keeps references in registers across calls,
 * so the shim spills the registers to the stack before every scan ({@link ShimFeature#REGISTER_SPILL}): the register
 * windows on Xtensa, the callee-saved registers on Thumb-2 and RISC-V.
 * The entry point is a small wrapper that records the stack top the scan stops at and zeroes the stack below it, as
 * the assembly backends' entry prologue does, then calls {@code main} in a deeper frame. {@code main} is
 * {@code noinline}: LLVM would otherwise inline it into the wrapper, whose frame and register-window save areas lie
 * above the recorded top, and a collection would free objects only {@code main} still refers to.
 *
 * <h2>Threads</h2>
 * As in {@code XtensaAsmBackend}, a thread hands the carrier over at safepoints: every method entry
 * ({@code juno_thread_safepoint}) and loop backedge ({@code juno_thread_backedge}), and two carriers bracket each
 * runtime call with the runtime lock ({@code juno_java_leave}/{@code juno_java_return}). Unlike the assembly backends,
 * LLVM keeps values in registers across those calls, so every place another thread's frames can be scanned must find
 * them spilled: an RTOS saves every register when it switches a task out, a carrier parking for a collection
 * spills its own, and with {@link ShimFeature#REGISTER_SPILL} so does an Xtensa carrier leaving Java for the runtime.
 * A Thumb-2 or RISC-V spill does not outlive {@code juno_java_pause}, so there generated code clobbers the callee-saved registers
 * right before {@code juno_java_leave} instead, which leaves every value live across the runtime call in its frame.
 * With two carriers a {@code volatile} access is preceded by a {@code fence}, and a {@code long}/{@code double} field
 * goes through the runtime's spinlocked {@code juno_wide_load}/{@code juno_wide_store}, as on the assembly backends.
 * A core whose tick preempts at any instruction (the UNO R4's) needs no safepoints; every other core gets them as
 * above, the Portenta H7's Mbed core included. With that tick a thread can lose the carrier between any two memory
 * accesses, so on one carrier a {@code volatile} access stands between two compiler-only fences. The tick finds
 * generated code by its address, between the two symbols of {@link RuntimeEntryPoints#preemptibleCode}, so there all
 * functions share one section: in sections of their own the linker would place them outside the two symbols and no
 * thread would ever be preempted.
 *
 * <h2>The Portenta H7's two carriers</h2>
 * The Cortex-M4 runs the Cortex-M7 image's code, so with two carriers that code is generated for the Cortex-M4
 * ({@link io.github.jabrena.juno.board.ArduinoCore#llvmCpu(int)}), whose single-precision FPU leaves {@code double}
 * arithmetic to libgcc's integer routines on both cores. A call to the board's libraries goes through the core's
 * native-call dispatcher ({@link LlvmNativeCallStubs}), a {@code volatile} load first drops the Cortex-M7's cached
 * copies ({@code CoreRuntime.volatileLoadAcquireFunction}), and the sketch carries the core's board options, main
 * launcher and Cortex-M4 image, as the Thumb-2 assembly backend's does.
 *
 * @since 0.3.0
 */
@SuppressWarnings("PMD.CyclomaticComplexity")
public final class LlvmBackend implements AsmBackend {
    /** Bytes of stack the entry wrapper zeroes below its frame. */
    private static final int STACK_ZERO_BYTES = 4096;
    /** The register-window save area right below the stack pointer, which the zeroing skips. */
    private static final int WINDOW_SAVE_BYTES = 16;
    /**
     * Bytes above the wrapper's stack pointer the collector also scans: the wrapper's own frame and its window save
     * areas, where LLVM may spill the registers of the frames below; the excess reaches into the sketch's
     * {@code setup()} frame, which only adds conservative roots.
     */
    private static final int STACK_TOP_SLACK_BYTES = 64;
    /**
     * Every function's attributes: no unwind tables, and no jump tables, since Espressif LLVM leaves a jump table's
     * {@code .rodata} section current when it opens the next function's literal pool, which then lands beyond
     * {@code l32r}'s reach and fails the link ({@code -fno-jump-tables} does not apply to IR input).
     */
    private static final String FUNCTION_ATTRIBUTES = "nounwind \"no-jump-tables\"=\"true\"";
    /** Clobbers the Thumb-2 callee-saved registers, so no value LLVM keeps live across this point stays in one. */
    private static final String THUMB2_CALLEE_SAVED_CLOBBER =
            "  call void asm sideeffect \"\", \"~{r4},~{r5},~{r6},~{r7},~{r8},~{r9},~{r10},~{r11}\"()\n";

    /** The same for RISC-V, whose callee-saved integer registers are {@code s0} to {@code s11}. */
    private static final String RISCV_CALLEE_SAVED_CLOBBER = "  call void asm sideeffect \"\", \"~{s0},~{s1},~{s2},"
            + "~{s3},~{s4},~{s5},~{s6},~{s7},~{s8},~{s9},~{s10},~{s11}\"()\n";

    private final CoreRuntimes coreRuntimes = new CoreRuntimes();
    private final RuntimeEntryPoints runtimeEntryPoints = new RuntimeEntryPoints();
    private final LlvmNativeCallStubs nativeCallStubs = new LlvmNativeCallStubs();
    private final Map<MethodRef, String> functionLabels = new LinkedHashMap<>();
    private final Set<ShimFeature> features = EnumSet.noneOf(ShimFeature.class);
    private final Set<Intrinsic> usedMath = EnumSet.noneOf(Intrinsic.class);
    private final List<String> clinitLabels = new ArrayList<>();
    private final boolean gcLoggingEnabled;
    private final Board board;
    private final ResolvedRuntimeConfig runtimeConfig;
    private final LlvmToolchain toolchain;
    private final String cpu;
    private final String triple;
    private final ProgramLayout.DataDirectives dataDirectives;
    private boolean usesThreads;
    private boolean usesWatchdog;
    /** Carriers the program's code runs on: the configured count with threads, otherwise one. */
    private int imageCarriers;
    private MethodRef entryPoint;
    private String entryLabel;
    private ProgramLayout layout;
    private LlvmEmitter llvm;
    private LlvmIntArithmeticLowering ints;
    private LlvmWideArithmeticLowering wides;
    private LlvmMemoryLowering memory;
    private LlvmLambdaLowering lambdas;
    private LlvmIntrinsicTarget intrinsicTarget;
    /** On AVR, the thunks the program's shim calls go through; {@code null} on the other cores. */
    private @Nullable LlvmAvrShimCalls avrShimCalls;
    private IntrinsicLowering intrinsics;
    /** The method being emitted, laid out only because the intrinsic table's interface takes a frame. */
    private FrameLayout frame;

    // entryPoint, layout, llvm and the lowering helpers are per-program state that generate() assigns before any use.
    @SuppressWarnings("NullAway.Init")
    public LlvmBackend(boolean gcLoggingEnabled, Board board, ResolvedRuntimeConfig runtimeConfig, LlvmToolchain toolchain) {
        Architecture architecture = board.core().architecture();
        this.cpu = board.core().llvmCpu().orElseThrow(() -> architecture.unsupported(
                "the LLVM backend for the " + board.displayName() + " (no LLVM CPU known for its core)"));
        this.triple = board.core().llvmTriple().orElseThrow(() -> architecture.unsupported(
                "the LLVM backend for the " + board.displayName() + " (no LLVM target triple known for its core)"));
        this.dataDirectives = switch (architecture) {
            case AVR -> ProgramLayout.DataDirectives.AVR;
            case XTENSA -> ProgramLayout.DataDirectives.XTENSA;
            case THUMB2 -> ProgramLayout.DataDirectives.THUMB2;
            case RISCV32 -> ProgramLayout.DataDirectives.RISCV32;
        };
        this.gcLoggingEnabled = gcLoggingEnabled;
        this.board = board;
        this.runtimeConfig = runtimeConfig;
        this.toolchain = toolchain;
    }

    @Override
    public GeneratedCode generate(IrProgram program) {
        String module = module(program);
        String imageCpu = board.core().llvmCpu(imageCarriers).orElse(cpu);
        boolean preemptibleRange = usesThreads && !preemptsAtSafepoints();
        String generatedAssembly = toolchain.compile(module, triple, imageCpu,
                board.core().llvmFloatOptions(imageCarriers), !preemptibleRange);
        if (preemptibleRange) {
            // Clang ends its file in .note.GNU-stack, where the end symbol would not follow the code.
            generatedAssembly += "\n    .text";
        }
        if (board.core().architecture() == Architecture.THUMB2) {
            generatedAssembly = runtimeEntryPoints.preemptibleCode(usesThreads, generatedAssembly).toString();
        }
        StringBuilder assembly = new StringBuilder()
                .append("# Generated by Juno's LLVM backend (clang -O2 ")
                .append(triple.equals("avr") ? "-mmcu=" : "-mcpu=").append(imageCpu).append("). Do not edit.\n")
                .append("# Author: Juan Antonio Brena Moral\n")
                .append("# Entry point: ").append(program.entryPoint().displayName()).append('\n')
                .append(generatedAssembly);
        nativeCallStubs.appendTo(assembly);
        layout.emitDataSections(assembly, dataDirectives);
        if (board.core().architecture() != Architecture.AVR) {
            features.add(ShimFeature.REGISTER_SPILL);
        }
        CoreRuntime coreRuntime = coreRuntimes.of(board.core());
        LlvmAvrShimCalls thunks = avrShimCalls;
        String runtimeShim = thunks != null
                ? new AvrRuntimeShim(coreRuntime, runtimeConfig, gcLoggingEnabled, features, usedMath,
                        layout.throwableClasses(), thunks.functions(), thunks.argumentWords(),
                        program.watchdogTimeoutMillis()).generate()
                : new RuntimeShim(coreRuntime, runtimeConfig, gcLoggingEnabled, features, usedMath,
                        layout.throwableClasses(), program.watchdogTimeoutMillis()).generate();
        return new GeneratedCode(assembly.toString(), runtimeShim, entryLabel, coreRuntime.fqbnOptions(imageCarriers),
                coreRuntime.mainLauncher(imageCarriers), coreRuntime.coprocessorImage(imageCarriers));
    }

    /** The program as one LLVM IR module, before clang. */
    String module(IrProgram program) {
        usesThreads = runtimeEntryPoints.usesThreads(program);
        usesWatchdog = program.watchdogTimeoutMillis().isPresent();
        InputStreamRoute inputStreamRoute = runtimeEntryPoints.inputStreamRoute(program);
        entryPoint = program.entryPoint();
        entryLabel = "juno_" + simpleName(entryPoint) + "_asm";
        for (int index = 0; index < program.methods().size(); index++) {
            MethodRef reference = program.methods().get(index).reference();
            String label = reference.equals(entryPoint) ? "juno_" + simpleName(reference) + "_main"
                    : RuntimeEntryPoints.SYMBOLS.getOrDefault(reference, "juno_fn" + index);
            functionLabels.put(reference, label);
        }
        // In dependency order, as a JVM's first-use initialization runs them (see IrProgram#staticInitializerOrder).
        for (MethodRef initializer : program.staticInitializerOrder()) {
            clinitLabels.add(Objects.requireNonNull(functionLabels.get(initializer)));
        }
        Set<String> defined = new HashSet<>(functionLabels.values());
        defined.add(entryLabel);
        layout = new ProgramLayout(program);
        llvm = new LlvmEmitter(board.core().architecture(), layout.stringLiteralSymbols(), defined);
        ints = new LlvmIntArithmeticLowering(llvm);
        int carrierCount = runtimeConfig.carrierCount();
        boolean dualCarrier = usesThreads && carrierCount > 1;
        imageCarriers = dualCarrier ? carrierCount : 1;
        CoreRuntime coreRuntime = coreRuntimes.of(board.core());
        // A core whose carriers need out-of-line double helpers also needs the runtime's remainder (see the lowering).
        wides = new LlvmWideArithmeticLowering(llvm, ints, board.core().architecture(), features,
                coreRuntime.doubleHelpers(imageCarriers).isPresent());
        String allocationFunction = board.core().architecture() == Architecture.AVR ? "juno_avr_alloc" : "juno_alloc";
        memory = new LlvmMemoryLowering(llvm, layout, new LlvmCarrierAccess(llvm, dualCarrier,
                usesThreads && !preemptsAtSafepoints(), coreRuntime.volatileLoadAcquireFunction(imageCarriers)),
                allocationFunction);
        lambdas = new LlvmLambdaLowering(llvm, layout, memory, functionLabels);
        String leaveClobber = dualCarrier ? leaveClobber(board.core().architecture()) : "";
        avrShimCalls = board.core().architecture() == Architecture.AVR ? new LlvmAvrShimCalls() : null;
        intrinsicTarget = new LlvmIntrinsicTarget(llvm, dualCarrier, leaveClobber, nativeCallStubs, avrShimCalls);
        intrinsics = new IntrinsicLowering(intrinsicTarget, coreRuntime, board,
                board.onboardSdChipSelect(), features, usedMath, usesThreads, inputStreamRoute, carrierCount);

        StringBuilder functions = new StringBuilder();
        for (IrMethod method : program.methods()) {
            emitMethod(functions, method);
        }
        emitEntryWrapper(functions);
        StringBuilder module = new StringBuilder()
                .append("; Generated by Juno's LLVM backend. Do not edit.\n")
                .append("; Entry point: ").append(program.entryPoint().displayName()).append("\n\n");
        llvm.appendDeclarations(module);
        LlvmAvrShimCalls thunks = avrShimCalls;
        if (thunks != null) {
            thunks.appendArgumentArea(module);
        }
        if (board.core().architecture() == Architecture.THUMB2) {
            module.append("define ptr @juno_stack_pointer() {\n")
                    .append("entry:\n")
                    .append("  %sp = call ptr asm sideeffect \"mov $0, sp\", \"=r\"()\n")
                    .append("  ret ptr %sp\n}\n\n");
        } else {
            module.append("declare ptr @llvm.stacksave.p0()\n\n");
        }
        module.append(functions);
        return module.toString();
    }

    /** The clobber ahead of {@code juno_java_leave}, or empty where the runtime's own spill outlives that call. */
    private static String leaveClobber(Architecture architecture) {
        return switch (architecture) {
            case THUMB2 -> THUMB2_CALLEE_SAVED_CLOBBER;
            case RISCV32 -> RISCV_CALLEE_SAVED_CLOBBER;
            case AVR, XTENSA -> "";
        };
    }

    private String simpleName(MethodRef method) {
        String owner = method.owner();
        return owner.substring(owner.lastIndexOf('/') + 1);
    }

    /**
     * The symbol the sketch calls: records the stack top, zeroes {@link #STACK_ZERO_BYTES} below its frame with
     * volatile stores (a {@code memset} call would clear its own frame), then runs {@code main}.
     */
    private void emitEntryWrapper(StringBuilder output) {
        llvm.beginFunction();
        String body = Objects.requireNonNull(functionLabels.get(entryPoint));
        String pointerType = llvm.pointerIntegerType();
        boolean avr = board.core().architecture() == Architecture.AVR;
        boolean xtensa = board.core().architecture() == Architecture.XTENSA;
        int stackZeroBytes = avr ? 512 : STACK_ZERO_BYTES;
        int windowSaveBytes = xtensa ? WINDOW_SAVE_BYTES : 0;
        int stackTopSlackBytes = avr ? 16 : xtensa ? STACK_TOP_SLACK_BYTES : 64;
        String stackPointer = board.core().architecture() == Architecture.THUMB2
                ? "@juno_stack_pointer" : "@llvm.stacksave.p0";
        output.append("define void @").append(entryLabel).append("(i32 %argument) ").append(FUNCTION_ATTRIBUTES)
                .append(" {\n")
                .append("entry:\n")
                .append("  %sp = call ptr ").append(stackPointer).append("()\n")
                .append("  %spWord = ptrtoint ptr %sp to ").append(pointerType).append('\n')
                .append("  %top = add ").append(pointerType).append(" %spWord, ").append(stackTopSlackBytes).append('\n')
                .append("  store volatile ").append(pointerType).append(" %top, ptr ")
                .append(llvm.dataSymbol("juno_gc_stack_top"))
                .append(", align ").append(avr ? 2 : 4).append("\n")
                .append("  %low = sub ").append(pointerType).append(" %spWord, ").append(stackZeroBytes).append('\n')
                .append("  %high = sub ").append(pointerType).append(" %spWord, ").append(windowSaveBytes).append('\n')
                .append("  br label %zero\n")
                .append("zero:\n")
                .append("  %cursor = phi ").append(pointerType).append(" [ %low, %entry ], [ %next, %zeroWord ]\n")
                .append("  %more = icmp ult ").append(pointerType).append(" %cursor, %high\n")
                .append("  br i1 %more, label %zeroWord, label %run\n")
                .append("zeroWord:\n")
                .append("  %word = inttoptr ").append(pointerType).append(" %cursor to ptr\n")
                .append("  store volatile i32 0, ptr %word, align 4\n")
                .append("  %next = add ").append(pointerType).append(" %cursor, 4\n")
                .append("  br label %zero\n")
                .append("run:\n");
        llvm.callVoid(output, body, List.of("%argument"));
        output.append("  ret void\n}\n");
    }

    private void emitMethod(StringBuilder output, IrMethod method) {
        llvm.beginFunction();
        MethodRef reference = method.reference();
        String label = Objects.requireNonNull(functionLabels.get(reference));
        boolean isEntryPoint = reference.equals(entryPoint);
        Descriptor descriptor = Descriptor.parse(reference.descriptor());
        List<String> parameterTypes = new ArrayList<>();
        if (!method.isStatic()) {
            parameterTypes.add("L");
        }
        parameterTypes.addAll(descriptor.parameters());
        String returnType = returnType(descriptor);
        frame = FrameLayout.packed(method);

        StringBuilder body = new StringBuilder();
        for (IrBasicBlock block : method.blocks()) {
            body.append(blockLabel(block.start())).append(":\n");
            for (IrInstruction instruction : block.instructions()) {
                emitInstruction(body, instruction);
            }
            emitTerminator(body, block, isEntryPoint, returnType);
        }

        boolean external = !isEntryPoint && RuntimeEntryPoints.SYMBOLS.containsValue(label);
        output.append('\n').append("define ").append(external ? "" : "internal ").append(returnType).append(" @")
                .append(label).append('(');
        for (int index = 0; index < parameterTypes.size(); index++) {
            output.append(index > 0 ? ", " : "").append(parameterType(parameterTypes.get(index))).append(" %argument")
                    .append(index);
        }
        // main stays out of line: inlined into the entry wrapper, its frame would sit above the stack top the
        // wrapper records, where the collector never scans the references main keeps there.
        output.append(") ").append(FUNCTION_ATTRIBUTES).append(isEntryPoint ? " noinline" : "").append(" {\n")
                .append("entry:\n");
        int locals = method.maxLocals();
        if (locals > 0) {
            output.append("  %locals = alloca [").append(locals).append(" x i32], align 4\n");
        }
        for (Value value : method.values()) {
            output.append("  ").append(LlvmEmitter.slot(value)).append(" = alloca ")
                    .append(LlvmEmitter.slotType(value)).append(", align 4\n");
        }
        // JVMS 2.6.1: a long or double parameter takes two local slots.
        int local = 0;
        for (int index = 0; index < parameterTypes.size() && local < locals; index++) {
            String type = parameterType(parameterTypes.get(index));
            String slot = localSlot(output, local);
            output.append("  store ").append(type).append(" %argument").append(index).append(", ptr ").append(slot)
                    .append(", align 4\n");
            local += type.equals("i64") ? 2 : 1;
        }
        if (usesThreads && !isEntryPoint && preemptsAtSafepoints()) {
            // A safepoint: with the backedges this bounds how long a thread runs unpreempted, loop-free recursion
            // included.
            emitArmedSafepoint(output, "juno_thread_safepoint", null);
        }
        if (isEntryPoint && usesWatchdog) {
            llvm.callVoid(output, "juno_watchdog_begin");
        }
        if (isEntryPoint) {
            for (String clinitLabel : clinitLabels) {
                llvm.callVoid(output, clinitLabel);
                emitEscapeCheck(output);
            }
        }
        output.append("  br label %").append(blockLabel(method.blocks().getFirst().start())).append('\n')
                .append(body)
                .append("}\n");
    }

    private String returnType(Descriptor descriptor) {
        return descriptor.returnsVoid() ? "void" : parameterType(descriptor.returnType());
    }

    /** {@code i64} for a {@code long} or {@code double} (its bit pattern), else {@code i32}. */
    private String parameterType(String descriptorType) {
        return Descriptor.isLong(descriptorType) || Descriptor.isDouble(descriptorType) ? "i64" : "i32";
    }

    /** A pointer to word {@code local} of {@code %locals}. */
    private String localSlot(StringBuilder output, int local) {
        String pointer = llvm.temporary();
        output.append("  ").append(pointer).append(" = getelementptr i32, ptr %locals, i32 ").append(local)
                .append('\n');
        return pointer;
    }

    private void emitInstruction(StringBuilder output, IrInstruction instruction) {
        switch (instruction) {
            case IrInstruction.Const constant -> llvm.store(output, Integer.toString(constant.value()),
                    constant.target());
            case IrInstruction.LongConst constant -> {
                // The IR already splits a long into its low and high int words.
                llvm.store(output, Integer.toString((int) constant.value()), constant.targetLow());
                llvm.store(output, Integer.toString((int) (constant.value() >>> 32)), constant.targetHigh());
            }
            case IrInstruction.PackLong pack -> llvm.storeWide(output,
                    llvm.loadLong(output, pack.valueLow(), pack.valueHigh()), pack.target());
            case IrInstruction.UnpackLong unpack -> llvm.storeLong(output, llvm.loadWide(output, unpack.value()),
                    unpack.targetLow(), unpack.targetHigh());
            case IrInstruction.StringConst constant -> llvm.store(output, llvm.stringAddress(output,
                    constant.value()), constant.target());
            case IrInstruction.LoadLocal load -> {
                // A double local is its two words, read as one i64.
                String type = LlvmEmitter.slotType(load.target());
                String slot = localSlot(output, load.local());
                String word = llvm.temporary();
                output.append("  ").append(word).append(" = load ").append(type).append(", ptr ").append(slot)
                        .append(", align 4\n");
                llvm.storeAny(output, word, load.target());
            }
            case IrInstruction.StoreLocal store -> {
                String word = llvm.loadAny(output, store.value());
                String slot = localSlot(output, store.local());
                output.append("  store ").append(LlvmEmitter.slotType(store.value())).append(' ').append(word)
                        .append(", ptr ").append(slot).append(", align 4\n");
            }
            case IrInstruction.Binary binary -> ints.emitBinary(output, binary);
            case IrInstruction.Unary unary -> ints.emitUnary(output, unary);
            case IrInstruction.Compare compare -> ints.emitCompare(output, compare);
            case IrInstruction.Call call -> emitResolvedCall(output, call.method(), call.arguments(), call.target());
            case IrInstruction.InterfaceCall call -> emitInterfaceCall(output, call);
            case IrInstruction.LambdaCreate lambda -> lambdas.emitCreate(output, lambda);
            case IrInstruction.LambdaCall call -> lambdas.emitCall(output, call);
            case IrInstruction.IntrinsicCall call -> {
                intrinsics.emit(output, frame, call);
                intrinsicTarget.flush(output);
            }
            case IrInstruction.NewObject object -> memory.emitNewObject(output, object);
            case IrInstruction.LoadField load -> memory.emitLoadField(output, load);
            case IrInstruction.StoreField store -> memory.emitStoreField(output, store);
            case IrInstruction.LoadStatic load -> memory.emitLoadStatic(output, load);
            case IrInstruction.StoreStatic store -> memory.emitStoreStatic(output, store);
            case IrInstruction.IntArrayConst array -> memory.emitIntArrayConst(output, array);
            case IrInstruction.ConstantTableRef table -> memory.emitConstantTableRef(output, table);
            case IrInstruction.NewArray newArray -> memory.emitNewArray(output, newArray);
            case IrInstruction.DynamicNewArray newArray -> memory.emitDynamicNewArray(output, newArray);
            case IrInstruction.NewMultiArray array -> memory.emitNewMultiArray(output, array);
            case IrInstruction.ArrayLoad load -> memory.emitArrayLoad(output, load);
            case IrInstruction.ArrayStore store -> memory.emitArrayStore(output, store);
            case IrInstruction.BoundsCheck check -> memory.emitBoundsCheck(output, check);
            case IrInstruction.ArrayBoundsCheck check -> memory.emitArrayBoundsCheck(output, check);
            case IrInstruction.ArrayLength length -> memory.emitArrayLength(output, length);
            case IrInstruction.NullCheck check -> memory.emitNullCheck(output, check);
            case IrInstruction.InstanceOf check -> memory.emitInstanceOf(output, check);
            case IrInstruction.Panic ignored -> {
                llvm.callNoReturn(output, "juno_panic");
                output.append(llvm.newLabel("afterPanic")).append(":\n");
            }
            default -> wides.emit(output, instruction);
        }
    }

    private void emitResolvedCall(StringBuilder output, MethodRef method, List<Value> argumentValues,
                                  Optional<Value> target) {
        String label = functionLabels.get(method);
        if (label == null) {
            throw llvm.unsupported("call to unresolved method " + method.displayName());
        }
        List<String> types = new ArrayList<>(argumentValues.size());
        List<String> arguments = new ArrayList<>(argumentValues.size());
        for (Value argument : argumentValues) {
            types.add(LlvmEmitter.slotType(argument));
            arguments.add(llvm.loadAny(output, argument));
        }
        Descriptor descriptor = Descriptor.parse(method.descriptor());
        if (descriptor.returnsVoid()) {
            llvm.callVoid(output, label, types, arguments);
            return;
        }
        String result = llvm.call(output, returnType(descriptor), label, types, arguments);
        target.ifPresent(value -> llvm.storeAny(output, result, value));
    }

    /**
     * A closed-world interface or virtual call: a {@code switch} on the receiver's type id word, one block per
     * possible target calling its method directly, and a panic when no target matches (as the assembly backends do).
     */
    private void emitInterfaceCall(StringBuilder output, IrInstruction.InterfaceCall call) {
        String receiver = llvm.load(output, call.arguments().getFirst());
        String typeId = llvm.temporary();
        String pointer = llvm.address(output, receiver, 0);
        output.append("  ").append(typeId).append(" = load i32, ptr ").append(pointer).append(", align 4\n");
        String done = llvm.newLabel("interfaceDone");
        String noTarget = llvm.newLabel("interfaceNoTarget");
        List<String> labels = new ArrayList<>(call.targets().size());
        output.append("  switch i32 ").append(typeId).append(", label %").append(noTarget).append(" [");
        for (InterfaceTarget target : call.targets()) {
            String label = llvm.newLabel("interfaceTarget");
            labels.add(label);
            output.append(" i32 ").append(target.typeId()).append(", label %").append(label);
        }
        output.append(" ]\n");
        for (int index = 0; index < call.targets().size(); index++) {
            InterfaceTarget target = call.targets().get(index);
            output.append(labels.get(index)).append(":\n");
            LambdaSite lambda = target.lambda();
            if (lambda != null) {
                lambdas.emitCall(output, new IrInstruction.LambdaCall(call.target(), lambda, call.arguments()));
            } else {
                emitResolvedCall(output, target.method(), call.arguments(), call.target());
            }
            output.append("  br label %").append(done).append('\n');
        }
        output.append(noTarget).append(":\n");
        llvm.callNoReturn(output, "juno_panic");
        output.append(done).append(":\n");
    }

    private void emitTerminator(StringBuilder output, IrBasicBlock block, boolean isEntryPoint, String returnType) {
        switch (block.terminator()) {
            case IrTerminator.Jump jump -> {
                emitYieldIfBackedge(output, block.start(), jump.target());
                output.append("  br label %").append(blockLabel(jump.target())).append('\n');
            }
            case IrTerminator.Branch branch -> {
                emitYieldIfBackedge(output, block.start(), Math.min(branch.trueTarget(), branch.falseTarget()));
                String condition = llvm.load(output, branch.condition());
                String holds = llvm.temporary();
                output.append("  ").append(holds).append(" = icmp ne i32 ").append(condition).append(", 0\n")
                        .append("  br i1 ").append(holds).append(", label %")
                        .append(blockLabel(branch.trueTarget())).append(", label %")
                        .append(blockLabel(branch.falseTarget())).append('\n');
            }
            case IrTerminator.Return returned -> {
                if (isEntryPoint) {
                    emitMainExit(output);
                }
                Optional<Value> value = returned.value();
                if (value.isPresent()) {
                    String word = llvm.loadAny(output, value.get());
                    output.append("  ret ").append(LlvmEmitter.slotType(value.get())).append(' ').append(word)
                            .append('\n');
                } else if (returnType.equals("void")) {
                    output.append("  ret void\n");
                } else {
                    // A pending exception returns early from a non-void method: the caller checks the exception,
                    // never the result.
                    output.append("  ret ").append(returnType).append(" 0\n");
                }
            }
            case IrTerminator.Switch switched -> {
                int earliest = switched.defaultTarget();
                for (int target : switched.targets()) {
                    earliest = Math.min(earliest, target);
                }
                emitYieldIfBackedge(output, block.start(), earliest);
                String selector = llvm.load(output, switched.selector());
                output.append("  switch i32 ").append(selector).append(", label %")
                        .append(blockLabel(switched.defaultTarget())).append(" [");
                for (int index = 0; index < switched.keys().size(); index++) {
                    output.append(" i32 ").append(switched.keys().get(index)).append(", label %")
                            .append(blockLabel(switched.targets().get(index)));
                }
                output.append(" ]\n");
            }
        }
    }

    private String blockLabel(int start) {
        return "b" + start;
    }

    /**
     * Lets FreeRTOS run other tasks from loop backedges, through the core's {@code yield()} at most once a millisecond
     * ({@code juno_backedge_yield}), and with Juno threads hands the carrier to the next one once this thread's time
     * slice is over. A terminator polls once, however many of its targets lie behind it.
     */
    private void emitYieldIfBackedge(StringBuilder output, int blockStart, int earliestTarget) {
        if (earliestTarget <= blockStart) {
            if (board.core().architecture() == Architecture.AVR && !usesThreads) {
                return;
            }
            // Without threads, the shim's yield() feeds the watchdog itself, once a millisecond.
            if (usesWatchdog && usesThreads) {
                llvm.callVoid(output, "juno_watchdog_refresh");
            }
            if (!usesThreads) {
                llvm.callVoid(output, backedgeYieldFunction());
            } else {
                boolean yields = board.core().architecture() != Architecture.AVR
                        && coreRuntimes.of(board.core()).yieldsOnUnarmedBackedges();
                emitArmedSafepoint(output, "juno_thread_backedge", yields ? backedgeYieldFunction() : null);
            }
        }
    }

    /**
     * Whether threads hand the carrier over at safepoints: on AVR, whose shim always preempts there, and on every core
     * whose port brings no tick that preempts at any instruction (the ESP32's and the Portenta H7's Mbed core).
     */
    private boolean preemptsAtSafepoints() {
        return board.core().architecture() == Architecture.AVR || !coreRuntimes.of(board.core()).preemptsAsynchronously();
    }

    private String backedgeYieldFunction() {
        return switch (board.core().architecture()) {
            case XTENSA, RISCV32 -> "juno_backedge_yield";
            case AVR, THUMB2 -> "yield";
        };
    }

    /**
     * Calls a thread safepoint only while the runtime arms it ({@code juno_safepoint_armed}: another thread lives or
     * a collection stops the world), and otherwise {@code unarmed}, if any: what the same spot calls in a program
     * without threads. A call on every method entry and backedge made CPU-bound code several times slower for the
     * whole run of a program that once started a thread. The load is volatile, so it is never hoisted out of a loop.
     */
    private void emitArmedSafepoint(StringBuilder output, String safepoint, @Nullable String unarmed) {
        String flag = llvm.temporary();
        String armed = llvm.temporary();
        String call = llvm.newLabel("safepointArmed");
        String done = llvm.newLabel("safepointDone");
        String idle = unarmed == null ? done : llvm.newLabel("safepointIdle");
        output.append("  ").append(flag).append(" = load volatile i32, ptr ").append(llvm.dataSymbol("juno_safepoint_armed"))
                .append(", align ").append(board.core().architecture() == Architecture.AVR ? 2 : 4).append('\n')
                .append("  ").append(armed).append(" = icmp ne i32 ").append(flag).append(", 0\n")
                .append("  br i1 ").append(armed).append(", label %").append(call).append(", label %").append(idle)
                .append('\n')
                .append(call).append(":\n");
        llvm.callVoid(output, safepoint);
        output.append("  br label %").append(done).append('\n');
        if (unarmed != null) {
            output.append(idle).append(":\n");
            llvm.callVoid(output, unarmed);
            output.append("  br label %").append(done).append('\n');
        }
        output.append(done).append(":\n");
    }

    /**
     * Where {@code main} returns: report an exception nobody caught, then, as the JVM does, let every other non-daemon
     * thread finish before the program ends.
     */
    private void emitMainExit(StringBuilder output) {
        emitEscapeCheck(output);
        if (usesThreads) {
            features.add(ShimFeature.THREADS);
            llvm.callVoid(output, "juno_thread_main_exit");
        }
    }

    private void emitEscapeCheck(StringBuilder output) {
        if (!layout.throwableClasses().isEmpty()) {
            features.add(ShimFeature.EXCEPTIONS);
            llvm.callVoid(output, "juno_throw_check_escape");
        }
    }
}
