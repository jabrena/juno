## 1. Contract and capability model

- [x] 1.1 Evaluate `mlkem-native`, `mldsa-native`, `slhdsa-c`, and host-side `liboqs` against exact per-file license terms, maintenance, test evidence, entropy integration, footprint, and RA4M1 feasibility; do not assume Arduino R4 TLS support implies PQC support.
- [ ] 1.2 Define board-independent algorithm, parameter-set, operation, encoding, and buffer-size value types for ML-KEM, ML-DSA, and SLH-DSA.
- [ ] 1.3 Add explicit PQC provider capabilities separate from TLS capabilities, including unsupported-board diagnostics.
- [ ] 1.4 Add API architecture and zero-allocation rules for the new board-side security packages.

## 2. Standard API adapters

- [ ] 2.1 Implement the constrained `javax.crypto.KEM`-shaped ML-KEM API contract with caller-owned buffers.
- [ ] 2.2 Implement the constrained `java.security.Signature`-shaped ML-DSA and SLH-DSA API contract.
- [ ] 2.3 Implement static provider selection and deterministic unsupported-operation exceptions.
- [ ] 2.4 Register compiler intrinsics and linker reachability rules for only the supported API subset.

## 3. Native provider integration

- [ ] 3.1 Build a standalone `mlkem-native` footprint spike for the UNO R4 RA4M1 and document ML-KEM memory, entropy, timing, and code-size evidence. The deterministic experiment is complete; hardware-entropy evidence remains.
- [ ] 3.2 Build the corresponding `mldsa-native` spike only if the ML-KEM result is viable; record the same evidence and licensing inventory. The deterministic experiment is complete; hardware-entropy evidence remains.
- [x] 3.3 Keep `slhdsa-c` out of the board runtime until its production-readiness status changes and a separate review approves it.
- [x] 3.4 Use `liboqs` only as an optional host-side conformance/reference implementation unless a later board study proves it suitable.
- [x] 3.5 Obtain explicit approval before adding any Maven, native, or Arduino dependency.
- [ ] 3.6 Add the provider adapter and generated shim only for boards with verified provider support.
- [ ] 3.7 Add board capability entries and fail-closed behavior for unsupported parameter sets and operations.

## 4. Verification and documentation

- [ ] 4.1 Add host-side conformance tests for encodings, parameter sets, invalid inputs, and deterministic failures.
- [ ] 4.2 Add compiler/linker tests for reachable and unreachable PQC operations and generated shim determinism.
- [ ] 4.3 Add zero-allocation and caller-buffer tests for board-side paths.
- [ ] 4.4 Add documentation and support-matrix entries that distinguish standalone PQC APIs from TLS 1.2-only HTTPS.
- [ ] 4.5 Validate that Phase 3 does not claim PQC or hybrid HTTPS; defer TLS integration to Phase 4.
