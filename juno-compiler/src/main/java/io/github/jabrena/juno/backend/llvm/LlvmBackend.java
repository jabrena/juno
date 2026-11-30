package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.ResolvedRuntimeConfig;
import io.github.jabrena.juno.backend.AsmBackend;
import io.github.jabrena.juno.backend.FrameLayout;
import io.github.jabrena.juno.backend.GeneratedCode;
import io.github.jabrena.juno.backend.IntrinsicLowering;
import io.github.jabrena.juno.backend.ProgramLayout;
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
import io.github.jabrena.juno.ir.IrBasicBlock;
import io.github.jabrena.juno.ir.IrInstruction;
import io.github.jabrena.juno.ir.IrMethod;
import io.github.jabrena.juno.ir.IrProgram;
import io.github.jabrena.juno.ir.IrTerminator;
import io.github.jabrena.juno.ir.Value;
import io.github.jabrena.juno.linker.Descriptor;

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
 * This first cut targets the Nano ESP32's Xtensa core and lowers {@code int} programs: arithmetic, comparisons,
 * branches and {@code switch}, static calls, objects, fields, statics, arrays and the intrinsic table. Threads, the
 * watchdog, {@code long}/{@code float}/{@code double} arithmetic (a {@code long} or {@code double} is only built, split
 * and passed to the shim), interface calls and lambdas fail with a
 * {@link CompileException}.
 *
 * <h2>Garbage collection</h2>
 * The conservative collector scans the stack, not registers, and LLVM keeps references in registers across calls,
 * so the shim spills the register windows to the stack before every scan ({@link ShimFeature#REGISTER_WINDOW_SPILL}).
 * The entry point is a small wrapper that records the stack top the scan stops at and zeroes the stack below it, as
 * the assembly backends' entry prologue does, then calls {@code main} in a deeper frame.
 */
public final class LlvmBackend implements AsmBackend {
    /** Bytes of stack the entry wrapper zeroes below its frame, as {@code XtensaAsmBackend} does. */
    private static final int STACK_ZERO_BYTES = 4096;
    /** The register-window save area right below the stack pointer, which the zeroing skips. */
    private static final int WINDOW_SAVE_BYTES = 16;
    /**
     * Bytes above the wrapper's stack pointer the collector also scans: the wrapper's own frame and its window save
     * areas, where LLVM may spill the registers of the frames below; the excess reaches into the sketch's
     * {@code setup()} frame, which only adds conservative roots.
     */
    private static final int STACK_TOP_SLACK_BYTES = 64;

    private final CoreRuntimes coreRuntimes = new CoreRuntimes();
    private final RuntimeEntryPoints runtimeEntryPoints = new RuntimeEntryPoints();
    private final Map<MethodRef, String> functionLabels = new LinkedHashMap<>();
    private final Set<ShimFeature> features = EnumSet.noneOf(ShimFeature.class);
    private final Set<Intrinsic> usedMath = EnumSet.noneOf(Intrinsic.class);
    private final List<String> clinitLabels = new ArrayList<>();
    private final boolean gcLoggingEnabled;
    private final Board board;
    private final ResolvedRuntimeConfig runtimeConfig;
    private final LlvmToolchain toolchain;
    private final String cpu;
    private MethodRef entryPoint;
    private String entryLabel;
    private ProgramLayout layout;
    private LlvmEmitter llvm;
    private LlvmIntArithmeticLowering ints;
    private LlvmMemoryLowering memory;
    private LlvmIntrinsicTarget intrinsicTarget;
    private IntrinsicLowering intrinsics;
    /** The method being emitted, laid out only because the intrinsic table's interface takes a frame. */
    private FrameLayout frame;

    // entryPoint, layout, llvm and the lowering helpers are per-program state that generate() assigns before any use.
    @SuppressWarnings("NullAway.Init")
    public LlvmBackend(boolean gcLoggingEnabled, Board board, ResolvedRuntimeConfig runtimeConfig, LlvmToolchain toolchain) {
        if (board.core().architecture() != Architecture.XTENSA) {
            throw board.core().architecture().unsupported("the LLVM backend (only Xtensa so far)");
        }
        this.cpu = board.core().llvmCpu().orElseThrow(() -> Architecture.XTENSA.unsupported(
                "the LLVM backend for the " + board.displayName() + " (no LLVM CPU known for its core)"));
        this.gcLoggingEnabled = gcLoggingEnabled;
        this.board = board;
        this.runtimeConfig = runtimeConfig;
        this.toolchain = toolchain;
    }

    @Override
    public GeneratedCode generate(IrProgram program) {
        String module = module(program);
        StringBuilder assembly = new StringBuilder()
                .append("# Generated by Juno's LLVM backend (clang -O2 -mcpu=").append(cpu).append("). Do not edit.\n")
                .append("# Author: Juan Antonio Brena Moral\n")
                .append("# Entry point: ").append(program.entryPoint().displayName()).append('\n')
                .append(toolchain.compile(module, "xtensa-esp-elf", cpu));
        layout.emitDataSections(assembly, ProgramLayout.DataDirectives.XTENSA);
        features.add(ShimFeature.REGISTER_WINDOW_SPILL);
        CoreRuntime coreRuntime = coreRuntimes.of(board.core());
        String runtimeShim = new RuntimeShim(coreRuntime, runtimeConfig, gcLoggingEnabled, features, usedMath,
                layout.throwableClasses(), program.watchdogTimeoutMillis()).generate();
        return new GeneratedCode(assembly.toString(), runtimeShim, entryLabel);
    }

    /** The program as one LLVM IR module, before clang. */
    String module(IrProgram program) {
        if (runtimeEntryPoints.usesThreads(program)) {
            throw Architecture.XTENSA.unsupported("LLVM backend: threads");
        }
        if (program.watchdogTimeoutMillis().isPresent()) {
            throw Architecture.XTENSA.unsupported("LLVM backend: the watchdog");
        }
        InputStreamRoute inputStreamRoute = runtimeEntryPoints.inputStreamRoute(program);
        entryPoint = program.entryPoint();
        entryLabel = "juno_" + simpleName(entryPoint) + "_asm";
        for (int index = 0; index < program.methods().size(); index++) {
            MethodRef reference = program.methods().get(index).reference();
            String label = reference.equals(entryPoint) ? "juno_" + simpleName(reference) + "_main"
                    : RuntimeEntryPoints.SYMBOLS.getOrDefault(reference, "juno_fn" + index);
            functionLabels.put(reference, label);
            if (reference.name().equals("<clinit>")) {
                clinitLabels.add(label);
            }
        }
        Set<String> defined = new HashSet<>(functionLabels.values());
        defined.add(entryLabel);
        layout = new ProgramLayout(program);
        llvm = new LlvmEmitter(Architecture.XTENSA, layout.stringLiteralSymbols(), defined);
        ints = new LlvmIntArithmeticLowering(llvm);
        memory = new LlvmMemoryLowering(llvm, layout);
        intrinsicTarget = new LlvmIntrinsicTarget(llvm);
        intrinsics = new IntrinsicLowering(intrinsicTarget, coreRuntimes.of(board.core()), board,
                board.onboardSdChipSelect(), features, usedMath, false, inputStreamRoute, 1);

        StringBuilder functions = new StringBuilder();
        for (IrMethod method : program.methods()) {
            emitMethod(functions, method);
        }
        emitEntryWrapper(functions);
        StringBuilder module = new StringBuilder()
                .append("; Generated by Juno's LLVM backend. Do not edit.\n")
                .append("; Entry point: ").append(program.entryPoint().displayName()).append("\n\n");
        llvm.appendDeclarations(module);
        module.append("declare ptr @llvm.stacksave.p0()\n\n").append(functions);
        return module.toString();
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
        output.append("define void @").append(entryLabel).append("(i32 %argument) nounwind {\n")
                .append("entry:\n")
                .append("  %sp = call ptr @llvm.stacksave.p0()\n")
                .append("  %spWord = ptrtoint ptr %sp to i32\n")
                .append("  %top = add i32 %spWord, ").append(STACK_TOP_SLACK_BYTES).append('\n')
                .append("  store volatile i32 %top, ptr ").append(llvm.dataSymbol("juno_gc_stack_top"))
                .append(", align 4\n")
                .append("  %low = sub i32 %spWord, ").append(STACK_ZERO_BYTES).append('\n')
                .append("  %high = sub i32 %spWord, ").append(WINDOW_SAVE_BYTES).append('\n')
                .append("  br label %zero\n")
                .append("zero:\n")
                .append("  %cursor = phi i32 [ %low, %entry ], [ %next, %zeroWord ]\n")
                .append("  %more = icmp ult i32 %cursor, %high\n")
                .append("  br i1 %more, label %zeroWord, label %run\n")
                .append("zeroWord:\n")
                .append("  %word = inttoptr i32 %cursor to ptr\n")
                .append("  store volatile i32 0, ptr %word, align 4\n")
                .append("  %next = add i32 %cursor, 4\n")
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
        for (String type : parameterTypes) {
            if (Descriptor.isLong(type) || Descriptor.isDouble(type)) {
                throw llvm.unsupported("long/double parameter of " + reference.displayName());
            }
        }
        String returnType = returnType(descriptor, reference);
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
            output.append(index > 0 ? ", " : "").append("i32 %argument").append(index);
        }
        output.append(") nounwind {\n")
                .append("entry:\n");
        int locals = method.maxLocals();
        if (locals > 0) {
            output.append("  %locals = alloca [").append(locals).append(" x i32], align 4\n");
        }
        for (Value value : method.values()) {
            output.append("  ").append(LlvmEmitter.slot(value)).append(" = alloca ")
                    .append(value.type().isWide() ? "i64" : "i32").append(", align 4\n");
        }
        for (int index = 0; index < parameterTypes.size() && index < locals; index++) {
            String slot = localSlot(output, index);
            output.append("  store i32 %argument").append(index).append(", ptr ").append(slot).append(", align 4\n");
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

    private String returnType(Descriptor descriptor, MethodRef reference) {
        if (descriptor.returnsVoid()) {
            return "void";
        }
        if (Descriptor.isLong(descriptor.returnType()) || Descriptor.isDouble(descriptor.returnType())) {
            throw llvm.unsupported("long/double result of " + reference.displayName());
        }
        return "i32";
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
            case IrInstruction.PackLong pack -> {
                String low = llvm.temporary();
                String high = llvm.temporary();
                String shifted = llvm.temporary();
                String wide = llvm.temporary();
                String lowWord = llvm.load(output, pack.valueLow());
                String highWord = llvm.load(output, pack.valueHigh());
                output.append("  ").append(low).append(" = zext i32 ").append(lowWord).append(" to i64\n")
                        .append("  ").append(high).append(" = zext i32 ").append(highWord).append(" to i64\n")
                        .append("  ").append(shifted).append(" = shl i64 ").append(high).append(", 32\n")
                        .append("  ").append(wide).append(" = or i64 ").append(shifted).append(", ").append(low)
                        .append('\n');
                llvm.storeWide(output, wide, pack.target());
            }
            case IrInstruction.UnpackLong unpack -> {
                String wide = llvm.loadWide(output, unpack.value());
                llvm.store(output, llvm.half(output, wide, 0), unpack.targetLow());
                llvm.store(output, llvm.half(output, wide, 32), unpack.targetHigh());
            }
            case IrInstruction.StringConst constant -> llvm.store(output, llvm.stringAddress(output,
                    constant.value()), constant.target());
            case IrInstruction.LoadLocal load -> {
                llvm.requireWord(load.target());
                String slot = localSlot(output, load.local());
                String word = llvm.temporary();
                output.append("  ").append(word).append(" = load i32, ptr ").append(slot).append(", align 4\n");
                llvm.store(output, word, load.target());
            }
            case IrInstruction.StoreLocal store -> {
                String word = llvm.load(output, store.value());
                String slot = localSlot(output, store.local());
                output.append("  store i32 ").append(word).append(", ptr ").append(slot).append(", align 4\n");
            }
            case IrInstruction.Binary binary -> ints.emitBinary(output, binary);
            case IrInstruction.Unary unary -> ints.emitUnary(output, unary);
            case IrInstruction.Compare compare -> ints.emitCompare(output, compare);
            case IrInstruction.Call call -> emitCall(output, call);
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
            case IrInstruction.ArrayLoad load -> memory.emitArrayLoad(output, load);
            case IrInstruction.ArrayStore store -> memory.emitArrayStore(output, store);
            case IrInstruction.BoundsCheck check -> memory.emitBoundsCheck(output, check);
            case IrInstruction.ArrayBoundsCheck check -> memory.emitArrayBoundsCheck(output, check);
            case IrInstruction.ArrayLength length -> memory.emitArrayLength(output, length);
            case IrInstruction.NullCheck check -> memory.emitNullCheck(output, check);
            case IrInstruction.Panic ignored -> {
                llvm.callNoReturn(output, "juno_panic");
                output.append(llvm.newLabel("afterPanic")).append(":\n");
            }
            default -> throw llvm.unsupported(instruction.getClass().getSimpleName());
        }
    }

    private void emitCall(StringBuilder output, IrInstruction.Call call) {
        String label = functionLabels.get(call.method());
        if (label == null) {
            throw llvm.unsupported("call to unresolved method " + call.method().displayName());
        }
        List<String> arguments = new ArrayList<>(call.arguments().size());
        for (Value argument : call.arguments()) {
            arguments.add(llvm.load(output, argument));
        }
        if (Descriptor.parse(call.method().descriptor()).returnsVoid()) {
            llvm.callVoid(output, label, arguments);
            return;
        }
        String result = llvm.callWord(output, label, arguments);
        call.target().ifPresent(target -> llvm.store(output, result, target));
    }

    private void emitTerminator(StringBuilder output, IrBasicBlock block, boolean isEntryPoint, String returnType) {
        switch (block.terminator()) {
            case IrTerminator.Jump jump -> {
                emitYieldIfBackedge(output, block.start(), jump.target());
                output.append("  br label %").append(blockLabel(jump.target())).append('\n');
            }
            case IrTerminator.Branch branch -> {
                emitYieldIfBackedge(output, block.start(), branch.trueTarget());
                emitYieldIfBackedge(output, block.start(), branch.falseTarget());
                String condition = llvm.load(output, branch.condition());
                String holds = llvm.temporary();
                output.append("  ").append(holds).append(" = icmp ne i32 ").append(condition).append(", 0\n")
                        .append("  br i1 ").append(holds).append(", label %")
                        .append(blockLabel(branch.trueTarget())).append(", label %")
                        .append(blockLabel(branch.falseTarget())).append('\n');
            }
            case IrTerminator.Return returned -> {
                if (isEntryPoint) {
                    emitEscapeCheck(output);
                }
                Optional<Value> value = returned.value();
                if (value.isPresent()) {
                    String word = llvm.load(output, value.get());
                    output.append("  ret i32 ").append(word).append('\n');
                } else if (returnType.equals("void")) {
                    output.append("  ret void\n");
                } else {
                    // A pending exception returns early from a non-void method: the caller checks the exception,
                    // never the result.
                    output.append("  ret ").append(returnType).append(" 0\n");
                }
            }
            case IrTerminator.Switch switched -> {
                for (int target : switched.targets()) {
                    emitYieldIfBackedge(output, block.start(), target);
                }
                emitYieldIfBackedge(output, block.start(), switched.defaultTarget());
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

    /** Lets FreeRTOS run other tasks on every loop backedge, through the core's {@code yield()}. */
    private void emitYieldIfBackedge(StringBuilder output, int blockStart, int target) {
        if (target <= blockStart) {
            llvm.callVoid(output, "yield");
        }
    }

    private void emitEscapeCheck(StringBuilder output) {
        if (!layout.throwableClasses().isEmpty()) {
            features.add(ShimFeature.EXCEPTIONS);
            llvm.callVoid(output, "juno_throw_check_escape");
        }
    }
}
