/**
 * The LLVM code generator: {@link io.github.jabrena.juno.backend.llvm.LlvmBackend} writes Juno IR as textual LLVM IR
 * and turns it into GNU assembly with an external {@code clang -O2}, so the sketch builds with arduino-cli as before.
 *
 * @since 0.3.0
 */
@NullMarked
package io.github.jabrena.juno.backend.llvm;

import org.jspecify.annotations.NullMarked;
