package io.github.jabrena.juno.analysis;

import io.github.jabrena.juno.CompileException;
import io.github.jabrena.juno.bytecode.Instruction;
import io.github.jabrena.juno.classfile.ExceptionHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Partitions a method's decoded instructions into {@link BasicBlock}s and resolves every branch target into
 * a CFG edge, replacing byte-offset jumps with an explicit block graph.
 *
 * @since 0.1.0
 */
public final class ControlFlowGraphBuilder {
    public ControlFlowGraph build(String methodDisplayName, List<Instruction> instructions) {
        return build(methodDisplayName, instructions, List.of());
    }

    /**
     * Every exception handler starts a block; an {@code athrow} ends one with a {@link Terminator.Throw}
     * edge to each handler covering it. Only explicit throws get handler edges: Juno's implicit runtime
     * failures (division by zero, bounds checks) and exceptions leaving a called method still panic.
     */
    public ControlFlowGraph build(String methodDisplayName, List<Instruction> instructions,
                                  List<ExceptionHandler> handlers) {
        NavigableMap<Integer, Instruction> byOffset = new TreeMap<>();
        for (Instruction instruction : instructions) {
            byOffset.put(instruction.offset(), instruction);
        }

        NavigableSet<Integer> leaders = new TreeSet<>();
        leaders.add(instructions.get(0).offset());
        for (ExceptionHandler handler : handlers) {
            if (!byOffset.containsKey(handler.handlerPc())) {
                throw new CompileException(methodDisplayName + ": invalid exception handler offset "
                        + handler.handlerPc());
            }
            leaders.add(handler.handlerPc());
        }
        for (Instruction instruction : instructions) {
            if (isSwitch(instruction.opcode())) {
                addSwitchLeader(methodDisplayName, byOffset, leaders, instruction, instruction.operandA());
                for (int targetOffset : instruction.switchOffsets()) {
                    addSwitchLeader(methodDisplayName, byOffset, leaders, instruction, targetOffset);
                }
            }
            if (isBranch(instruction.opcode())) {
                int target = instruction.offset() + instruction.operandA();
                if (!byOffset.containsKey(target)) {
                    throw new CompileException(methodDisplayName + " at bytecode offset "
                            + instruction.offset() + ": invalid branch target " + target);
                }
                leaders.add(target);
            }
            if (isBlockEnd(instruction.opcode())) {
                Integer next = byOffset.higherKey(instruction.offset());
                if (next != null) {
                    leaders.add(next);
                }
            }
        }

        List<BasicBlock> blocks = new ArrayList<>();
        List<Integer> leaderOffsets = List.copyOf(leaders);
        for (int index = 0; index < leaderOffsets.size(); index++) {
            int start = leaderOffsets.get(index);
            int endExclusive = index + 1 < leaderOffsets.size() ? leaderOffsets.get(index + 1) : Integer.MAX_VALUE;
            List<Instruction> blockInstructions = List.copyOf(byOffset.subMap(start, endExclusive).values());
            Instruction last = blockInstructions.get(blockInstructions.size() - 1);
            blocks.add(new BasicBlock(start, blockInstructions,
                    terminatorOf(methodDisplayName, last, byOffset, handlers)));
        }
        return new ControlFlowGraph(List.copyOf(blocks));
    }

    private Terminator terminatorOf(String methodDisplayName, Instruction last, NavigableMap<Integer, Instruction> byOffset,
                                    List<ExceptionHandler> handlers) {
        int opcode = last.opcode();
        if (opcode == 191) {
            return new Terminator.Throw(handlers.stream()
                    .filter(handler -> handler.covers(last.offset()))
                    .map(ExceptionHandler::handlerPc)
                    .distinct()
                    .toList());
        }
        if (opcode == 167) {
            return new Terminator.Jump(last.offset() + last.operandA());
        }
        if (isConditionalBranch(opcode)) {
            Integer falseTarget = byOffset.higherKey(last.offset());
            if (falseTarget == null) {
                throw new CompileException(methodDisplayName + " at bytecode offset " + last.offset()
                        + ": conditional branch must be followed by another instruction");
            }
            return new Terminator.Branch(last.offset() + last.operandA(), falseTarget);
        }
        if (isSwitch(opcode)) {
            List<Integer> targets = last.switchOffsets().stream()
                    .map(relative -> last.offset() + relative).toList();
            return new Terminator.Switch(last.switchKeys(), targets, last.offset() + last.operandA());
        }
        if (isReturn(opcode)) {
            return new Terminator.Return();
        }
        Integer next = byOffset.higherKey(last.offset());
        return next != null ? new Terminator.Fallthrough(next) : new Terminator.Return();
    }

    private boolean isBranch(int opcode) {
        return opcode == 167 || isConditionalBranch(opcode) || isSwitch(opcode);
    }

    private boolean isConditionalBranch(int opcode) {
        return (opcode >= 153 && opcode <= 166) || opcode == 198 || opcode == 199;
    }

    private boolean isBlockEnd(int opcode) {
        return isBranch(opcode) || isReturn(opcode) || opcode == 191;
    }

    private boolean isSwitch(int opcode) {
        return opcode == 170 || opcode == 171;
    }

    private void addSwitchLeader(String methodDisplayName, NavigableMap<Integer, Instruction> byOffset,
                                 NavigableSet<Integer> leaders, Instruction instruction, int relativeTarget) {
        int target = instruction.offset() + relativeTarget;
        if (!byOffset.containsKey(target)) {
            throw new CompileException(methodDisplayName + " at bytecode offset " + instruction.offset()
                    + ": invalid switch target " + target);
        }
        leaders.add(target);
    }

    private boolean isReturn(int opcode) {
        return opcode == 172 || opcode == 173 || opcode == 174 || opcode == 175 || opcode == 176
                || opcode == 177;
    }
}
