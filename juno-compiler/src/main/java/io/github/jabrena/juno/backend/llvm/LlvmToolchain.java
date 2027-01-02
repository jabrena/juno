package io.github.jabrena.juno.backend.llvm;

import io.github.jabrena.juno.CompileException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * An LLVM installation's {@code bin/clang}, run as an external tool like arduino-cli: it optimizes one module of LLVM
 * IR with the {@code -O2} pipeline (mem2reg, SROA, GVN, LICM, inlining; {@code llc} alone would only select
 * instructions) and writes GNU assembly for a target triple and CPU. The output is deterministic for one LLVM
 * version, so the toolchain should be pinned.
 *
 * @since 0.3.0
 */
public final class LlvmToolchain {
    /** The LLVM release shared by upstream LLVM and Espressif's LLVM fork. */
    public static final String VERSION = "22.1.4";

    private final Path executable;

    /** @param llvmHome an LLVM installation whose {@code bin/clang} has the target's backend */
    public LlvmToolchain(Path llvmHome) {
        this.executable = llvmHome.resolve("bin").resolve("clang");
    }

    /**
     * Compiles {@code module} with {@code -O2}, without unwind tables (whose {@code .cfi} directives the board
     * toolchain's assembler rejects) and without fusing a multiply and an add, which Java rounds separately; fails
     * with clang's own diagnostics when it rejects the module.
     *
     * @param targetOptions further target options, after the CPU: the core's floating-point ABI and FPU
     * @param functionSections whether each function gets its own section; without it they stay together, in order
     */
    String compile(String module, String triple, String cpu, List<String> targetOptions, boolean functionSections) {
        validate(triple);
        try {
            Path directory = Files.createTempDirectory("juno-llvm");
            try {
                Path input = directory.resolve("program.ll");
                Path output = directory.resolve("program.S");
                Files.writeString(input, module);
                String cpuOption = triple.equals("avr") ? "-mmcu=" : "-mcpu=";
                List<String> command = new java.util.ArrayList<>(List.of(executable.toString(), "--target=" + triple,
                        cpuOption + cpu));
                // Without the core's float ABI clang emits an object whose EABI attributes the core's link rejects.
                command.addAll(targetOptions);
                command.addAll(List.of("-O2", "-ffp-contract=off", "-fno-addrsig", "-S",
                        functionSections ? "-ffunction-sections" : "-fno-function-sections",
                        "-fdata-sections", "-fno-asynchronous-unwind-tables", "-fno-unwind-tables", "-x", "ir",
                        input.toString(), "-o", output.toString()));
                Process process = new ProcessBuilder(command)
                        .redirectErrorStream(true)
                        .start();
                String diagnostics = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                if (process.waitFor() != 0) {
                    throw new CompileException("clang rejected the generated LLVM IR:\n" + diagnostics);
                }
                return Files.readString(output);
            } finally {
                try (var files = Files.list(directory)) {
                    for (Path file : files.toList()) {
                        Files.deleteIfExists(file);
                    }
                }
                Files.deleteIfExists(directory);
            }
        } catch (IOException e) {
            throw new CompileException("Cannot run " + executable + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompileException("Interrupted while running " + executable);
        }
    }

    private void validate(String triple) {
        if (!Files.isExecutable(executable)) {
            throw new CompileException("The LLVM backend needs clang, and " + executable + " is not an executable: "
                    + "point -Djuno.llvm.home at an LLVM installation with the " + triple + " target");
        }
        String version = run(List.of("--version"));
        if (!version.contains("clang version " + VERSION)) {
            throw new CompileException("The LLVM backend needs LLVM " + VERSION + ", but " + executable
                    + " reports:\n" + version.trim());
        }
        String targets = run(List.of("--print-targets")).toLowerCase(java.util.Locale.ROOT);
        String requiredTarget = switch (triple) {
            case "avr" -> "avr";
            case "arm-none-eabi" -> "arm";
            case "xtensa-esp-elf" -> "xtensa";
            case "riscv32-esp-elf" -> "riscv32";
            default -> throw new CompileException("The LLVM backend has no toolchain target check for " + triple);
        };
        if (!targets.contains(requiredTarget)) {
            throw new CompileException("LLVM " + VERSION + " at " + executable + " does not provide the "
                    + requiredTarget + " target required by " + triple);
        }
    }

    private String run(List<String> arguments) {
        try {
            List<String> command = new java.util.ArrayList<>();
            command.add(executable.toString());
            command.addAll(arguments);
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) {
                throw new CompileException("Cannot validate LLVM toolchain " + executable + ":\n" + output);
            }
            return output;
        } catch (IOException e) {
            throw new CompileException("Cannot run " + executable + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompileException("Interrupted while validating " + executable);
        }
    }
}
