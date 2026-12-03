## Why

Juno's HTTPS hardening now makes classical TLS guarantees visible, but Phase 3 has no standardized programming model for post-quantum key establishment or signatures. A constrained, provider-backed subset of the standard Java APIs will let programs express PQC readiness without embedding cryptographic mathematics or claiming that current HTTPS is post-quantum secure.

The change is needed now to establish stable API and capability contracts before selecting board-native implementations, while preserving zero-allocation board constraints and keeping unsupported algorithms explicit. It does not make current HTTPS post-quantum: the present Arduino TLS stacks are generally TLS 1.2, so PQC HTTPS and hybrid TLS negotiation remain Phase 4 work.

## What Changes

- Add a board-side, standardized API surface for `javax.crypto.KEM`-style ML-KEM operations where a native provider exists.
- Add board-side, standardized API surfaces for `java.security.Signature`-style ML-DSA and SLH-DSA operations where a board provider supports them.
- Define statically resolved provider selection and capability reporting for supported algorithms, parameter sets, key formats, and operation limits.
- Require caller-owned buffers or fixed board arenas for board-side operations; do not expose a trust-all or silently software-fallback mode.
- Keep cryptographic mathematics in maintained, reviewed native providers; Juno supplies linking, validation, and API adaptation only.
- Preserve host-side compatibility for supported JDK APIs and make unsupported algorithms fail deterministically.
- Add conformance tests, compiler/linker reachability checks, and documentation for supported boards and providers.
- Report that these APIs provide standalone cryptographic operations only; do not advertise PQC HTTPS while a board's TLS stack remains TLS 1.2-only.
- Do not add a Maven dependency or vendor a cryptographic implementation as part of this proposal without a separate approved decision.
- Evaluate wolfSSL/wolfCrypt as the first native provider candidate for the UNO R4 RA4M1, subject to footprint and GPLv3/commercial-license approval.

## Capabilities

### New Capabilities

- `pqc-kem`: Provider-backed ML-KEM key generation, encapsulation, and decapsulation through a constrained standard API subset.
- `pqc-signatures`: Provider-backed ML-DSA and SLH-DSA signing and verification through a constrained standard API subset.
- `pqc-provider-capabilities`: Static provider selection, algorithm/parameter-set capability reporting, and deterministic unsupported-operation behavior.

### Modified Capabilities

None.

## Impact

- `juno-api`: new board-side security API types, annotations or capability values, and caller-owned buffer contracts.
- `juno-compiler`: intrinsic registration, closed-world provider linking, board capability validation, and deterministic native-call lowering.
- Board runtimes: provider adapters only for boards with an approved native implementation; unsupported boards remain explicit and fail closed.
- HTTPS: no Phase 3 change to TLS negotiation; hybrid/PQC HTTPS is deferred to Phase 4 and requires board TLS-stack support beyond the current TLS 1.2-only configurations.
- Tests: API, linker, generated assembly/shim, provider conformance, allocation, and architecture tests.
- Documentation: Phase 3 security/API guidance and board support matrix.
- Dependencies: no new Maven dependency is assumed; any native provider or build dependency requires a separate approval.
