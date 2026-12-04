## 1. Contract and capability model

- [x] 1.1 Evaluate `mlkem-native`, `mldsa-native`, `slhdsa-c`, and host-side `liboqs` against exact per-file license terms, maintenance, test evidence, entropy integration, footprint, and RA4M1 feasibility; do not assume Arduino R4 TLS support implies PQC support.
- [ ] 1.2 Define board-independent algorithm, parameter-set, operation, encoding, and buffer-size value types for ML-KEM, ML-DSA, and SLH-DSA.
- [ ] 1.3 Add explicit PQC provider capabilities separate from TLS capabilities, including unsupported-board diagnostics.
- [ ] 1.4 Add API architecture and zero-allocation rules for the new board-side security packages.

## 2. Standard API adapters

- [x] 2.1 Implement the constrained `javax.crypto.KEM`-shaped ML-KEM-512 API contract with caller-owned buffers; extend it for additional parameter sets only after provider review.
- [ ] 2.2 Implement the constrained `java.security.Signature`-shaped ML-DSA and SLH-DSA API contract.
- [x] 2.3 Implement static ML-KEM-512 provider selection and deterministic unsupported-operation exceptions; signature-provider selection remains open.
- [x] 2.4 Register compiler intrinsics and linker reachability rules for the supported ML-KEM-512 subset.

## 3. Native provider integration

- [x] 3.1 Build a standalone `mlkem-native` footprint spike for the UNO R4 RA4M1 and document ML-KEM memory, entropy, timing, and code-size evidence.
- [x] 3.2 Build the corresponding `mldsa-native` spike only if the ML-KEM result is viable; record the same evidence and licensing inventory.
- [x] 3.3 Keep `slhdsa-c` out of the board runtime until its production-readiness status changes and a separate review approves it.
- [x] 3.4 Use `liboqs` only as an optional host-side conformance/reference implementation unless a later board study proves it suitable.
- [x] 3.5 Obtain explicit approval before adding any Maven, native, or Arduino dependency.
- [x] 3.6 Add the `mlkem-native` provider adapter and generated shim only for the hardware-verified UNO R4 WiFi path.
- [x] 3.7 Add the UNO R4 WiFi capability entry and fail-closed behavior for unsupported boards, parameter sets and operations.

## 4. Verification and documentation

- [ ] 4.1 Add host-side conformance tests for encodings, parameter sets, invalid inputs, and deterministic failures.
- [x] 4.2 Add compiler/linker tests for reachable ML-KEM operations and generated shim determinism; add unreachable-operation cases with the remaining APIs.
- [ ] 4.3 Add zero-allocation and caller-buffer tests for board-side paths.
- [x] 4.4 Add documentation and support-matrix entries that distinguish standalone ML-KEM APIs from TLS 1.2-only HTTPS.
- [x] 4.5 Validate that Phase 3 does not claim PQC or hybrid HTTPS; defer TLS integration to Phase 4.

The completed work is the ML-KEM-512 slice of Phase 3. ML-DSA and SLH-DSA standard-shaped APIs, broader parameter-set
value types, signature-provider integration, and the remaining conformance/zero-allocation cases are intentionally
still open.
