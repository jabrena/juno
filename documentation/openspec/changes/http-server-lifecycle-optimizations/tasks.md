# Tasks

- [x] Sort registered contexts by descending prefix length and dispatch the first match.
- [x] Add a 2048-byte request-header bound.
- [x] Add HTTP/1.1 keep-alive framing and active-client reuse.
- [x] Add compiler regression assertions for parser and response lifecycle state.
- [x] Compile the UNO R4 benchmark with the ASM backend and Arduino CLI.
- [x] Run LLVM backend tests: 22 passed, 9 real-toolchain cases skipped without `JUNO_LLVM_HOME`.
- [x] Flash and monitor the UNO R4 benchmark.
- [x] Verify two keep-alive requests (`status=2`) and explicit close followed by a fresh request.
- [x] Carry HTTP and HTTPS backlog values through the API, intrinsic registry,
  linker capabilities, and generated transports.
- [x] Clamp ESP32/RP2350 listener limits and document the UNO R4 WiFiS3
  platform limitation.
- [x] Add backlog normalization and generated-runtime regression coverage.
- [x] Add a direct bulk-write path for large static response payloads.
- [ ] Introduce multiple concurrent HTTP workers; the current native transport
  has one shared parser/client/response state and must be redesigned before
  parallel handlers are safe.
