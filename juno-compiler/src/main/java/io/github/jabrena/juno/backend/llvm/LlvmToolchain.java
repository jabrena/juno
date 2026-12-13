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
 */
public final class LlvmToolchain {
    private final Path executable;

    /** @param llvmHome an LLVM installation whose {@code bin/clang} has the target's backend */
    public LlvmToolchain(Path llvmHome) {
        this.executable = llvmHome.resolve("bin").resolve("clang");
    }

    /**
     * Compiles {@code module} with {@code -O2}, without unwind tables (whose {@code .cfi} directives the board
     * toolchain's assembler rejects) and without fusing a multiply and an add, which Java rounds separately; fails
     * with clang's own diagnostics when it rejects the module.
     */
    String compile(String module, String triple, String cpu) {
        if (!Files.isExecutable(executable)) {
            throw new CompileException("The LLVM backend needs clang, and " + executable + " is not an executable: "
                    + "point -Djuno.llvm.home at an LLVM installation with the " + triple + " target");
        }
        try {
            Path directory = Files.createTempDirectory("juno-llvm");
            try {
                Path input = directory.resolve("program.ll");
                Path output = directory.resolve("program.S");
                Files.writeString(input, module);
                String cpuOption = triple.equals("avr") ? "-mmcu=" : "-mcpu=";
                List<String> command = new java.util.ArrayList<>(List.of(executable.toString(), "--target=" + triple,
                        cpuOption + cpu));
                if (triple.equals("arm-none-eabi")) {
                    // The Renesas core is built with the hard-float Cortex-M4 ABI; clang otherwise emits a soft-float
                    // object whose EABI attributes cannot be linked with arduino:renesas_uno.
                    command.addAll(List.of("-mfloat-abi=hard", "-mfpu=fpv4-sp-d16"));
                }
                command.addAll(List.of("-O2", "-ffp-contract=off", "-fno-addrsig", "-S", "-ffunction-sections",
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
}
