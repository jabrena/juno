package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsPolicy;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What to compile: a closed-world classpath plus the entry point's fully qualified class name.
 *
 * @param gcLoggingEnabled when {@code true}, the generated runtime shim's garbage collector prints
 *     one {@code Serial} line per collection (see {@link io.github.jabrena.juno.backend.thumb2.Thumb2AsmBackend}).
 * @param requestedBoard the target board (see {@code io.github.jabrena.juno.board.Board#fromId}), required when
 *     the entry point has no {@code @Board} annotation and otherwise required only when that annotation declares
 *     more than one board.
 * @param runtimeConfig the arena and task-stack capacities of the generated runtime; {@link RuntimeConfig#DEFAULT}
 *     when not given.
 * @param decisionModel the JEV1 file {@code DecisionModel.begin()} links into the firmware ({@code juno.dm.model});
 *     required only by a program that calls that method.
 * @param languageModel the JLM1 file {@code LanguageModel.begin()} links into the firmware ({@code juno.lm.model});
 *     required only by a program that calls that method.
 * @param llvmHome the LLVM installation whose {@code clang} optimizes and generates the code ({@code juno.llvm.home}); when present
 *     the LLVM backend replaces the board's assembly backend.
 */
public record CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                                  Optional<String> requestedBoard, RuntimeConfig runtimeConfig,
                                  Optional<Path> decisionModel, Optional<Path> languageModel,
                                  Optional<Path> llvmHome, TlsPolicy tlsPolicy) {
    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard, RuntimeConfig runtimeConfig,
                              Optional<Path> decisionModel, Optional<Path> languageModel) {
        this(classPath, mainClass, gcLoggingEnabled, requestedBoard, runtimeConfig, decisionModel, languageModel,
                Optional.empty(), TlsPolicy.DEFAULT);
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard, RuntimeConfig runtimeConfig,
                              Optional<Path> decisionModel, Optional<Path> languageModel,
                              Optional<Path> llvmHome) {
        this(classPath, mainClass, gcLoggingEnabled, requestedBoard, runtimeConfig, decisionModel, languageModel,
                llvmHome, TlsPolicy.DEFAULT);
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard, RuntimeConfig runtimeConfig,
                              Optional<Path> decisionModel, Optional<Path> languageModel,
                              Optional<Path> llvmHome, TlsPolicy tlsPolicy) {
        this.classPath = List.copyOf(classPath);
        this.mainClass = mainClass;
        this.gcLoggingEnabled = gcLoggingEnabled;
        this.requestedBoard = requestedBoard;
        this.runtimeConfig = runtimeConfig;
        this.decisionModel = decisionModel;
        this.languageModel = languageModel;
        this.llvmHome = llvmHome;
        this.tlsPolicy = tlsPolicy;
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard, TlsPolicy tlsPolicy) {
        this(classPath, mainClass, gcLoggingEnabled, requestedBoard, RuntimeConfig.DEFAULT, Optional.empty(),
                Optional.empty(), Optional.empty(), tlsPolicy);
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard, RuntimeConfig runtimeConfig) {
        this(classPath, mainClass, gcLoggingEnabled, requestedBoard, runtimeConfig, Optional.empty(),
                Optional.empty(), Optional.empty(), TlsPolicy.DEFAULT);
    }

    public CompilationRequest(List<Path> classPath, String mainClass) {
        this(classPath, mainClass, false, Optional.empty());
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled) {
        this(classPath, mainClass, gcLoggingEnabled, Optional.empty());
    }

    public CompilationRequest(List<Path> classPath, String mainClass, boolean gcLoggingEnabled,
                              Optional<String> requestedBoard) {
        this(classPath, mainClass, gcLoggingEnabled, requestedBoard, RuntimeConfig.DEFAULT);
    }
}
