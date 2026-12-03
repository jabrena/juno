## Context

Phase 1 and Phase 2 make classical HTTPS properties and failures explicit. The current board TLS stacks are generally TLS 1.2-only, and the Nano ESP32 validation confirms that the stock Arduino configuration does not enable mbedTLS TLS 1.3. That prevents Phase 4 hybrid/PQC HTTPS, but it does not prevent standalone application-level KEM or signature operations if a board has an approved native provider.

Juno's board API is zero-allocation and its compiler is closed-world: unsupported operations must be rejected during linking or fail explicitly at runtime. There are currently no PQC APIs or provider implementations in `juno-api` or `juno-compiler`.

The provider target remains open. Any candidate must provide maintained, reviewed implementations for the required algorithms and pass licensing, footprint, entropy, and RA4M1 feasibility checks before integration.

## License-compatible alternatives

The initial provider review is limited to permissive-license candidates. License compatibility is necessary but does not by itself approve a dependency; each source file, bundled test component, generated artifact, and attribution obligation must still be audited before redistribution.

| Candidate | Coverage | License evidence | Phase 3 assessment |
| --- | --- | --- | --- |
| `mlkem-native` | ML-KEM (FIPS 203) | Library sources offer Apache-2.0, ISC, or MIT terms; files carry their own SPDX identifiers. | First candidate for the UNO R4 footprint spike. It is portable C90, has a portable C backend, and is already consumed by several larger cryptographic projects, but RA4M1 measurements are still required. |
| `mldsa-native` | ML-DSA (FIPS 204) | Library sources offer Apache-2.0, ISC, or MIT terms; files carry their own SPDX identifiers. | Second candidate for the footprint spike. It has a portable C backend and ACVP/Wycheproof test coverage, but its key and signature buffers may be significant for the UNO R4 memory budget. |
| `slhdsa-c` | SLH-DSA (FIPS 205) | The project publishes MIT, Apache-2.0, and ISC terms. | Keep deferred. The project is portable and self-contained, but its current README explicitly says it is work in progress and not recommended for production-sensitive data. |
| `liboqs` | Common API covering standardized ML-KEM, ML-DSA, and SLH-DSA | MIT license in general, with separate licenses for some third-party modules. | Use as a host-side conformance/reference harness, not as the first board runtime. It is explicitly positioned for prototyping and experimentation and may bring more code and build surface than the RA4M1 can afford. |

The preferred evaluation order is therefore `mlkem-native` first, `mldsa-native` second, and `slhdsa-c` only after a separate production-readiness review. `liboqs` may support host-side cross-checks without becoming a board dependency. These are candidates, not a provider-selection decision.

## Goals / Non-Goals

**Goals:**

- Define a small, standard-shaped API contract for ML-KEM, ML-DSA, and SLH-DSA.
- Keep provider selection static and capability-driven.
- Make the current absence of board support explicit rather than pretending TLS 1.2 provides PQC security.
- Preserve caller-owned buffers, deterministic linking, and board allocation limits.
- Leave room for a maintained native provider to be added later without changing user-facing contracts.

**Non-Goals:**

- Implementing cryptographic mathematics in Java or Juno.
- Enabling PQC or hybrid HTTPS negotiation in Phase 3.
- Treating TLS 1.2 support as PQC support.
- Selecting a Maven dependency, native library, or provider without a separate approved decision.
- Adding a proprietary replacement for the standard Java API names.

## Decisions

- **Separate standalone PQC APIs from HTTPS.** KEM and signature operations are useful for application-level key exchange, envelopes, and identity even when HTTPS remains TLS 1.2. Hybrid HTTPS is deferred to Phase 4 and requires an upstream board TLS stack that supports the standardized combination.
- **Use Juno's existing JDK-alias pattern.** Board-side implementations will live under the existing `io.github.jabrena.juno.jdk` / `io.github.jabrena.juno.javax` namespaces and be read by the compiler as standard Java API names. This preserves host-side compilation and architecture boundaries.
- **Expose capabilities before providers.** Add explicit provider capability metadata for algorithm, parameter set, operation, maximum message/key sizes, and board support. Programs that request an unavailable provider or parameter set fail deterministically at link time.
- **Use provider-owned opaque handles with caller-owned byte arrays.** The API may use small immutable descriptors and opaque provider handles, but key material, ciphertext, signatures, and messages remain in caller-provided buffers. No per-loop collections, streams, or hidden heap allocation are permitted on the board.
- **Support only NIST-standard algorithm names.** The first contracts cover ML-KEM (FIPS 203), ML-DSA (FIPS 204), and SLH-DSA (FIPS 205). Parameter-set and encoding names must be provider metadata, not inferred from TLS version.
- **Prefer fail-closed behavior.** No fallback to classical algorithms, insecure providers, or software implementations is allowed unless explicitly selected and reported by a future capability contract.
- **Evaluate a provider before integrating it.** The UNO R4 WiFi's RA4M1 provides 32 KB SRAM and 256 KB flash, so the first proof must measure the smallest ML-KEM/ML-DSA configuration with no hidden allocation and caller-owned buffers. No source or binary may be added until the provider's license and maintenance decision is made.
- **Prefer separable permissive-license implementations.** The first review candidates are `mlkem-native`, `mldsa-native`, and `slhdsa-c`; `liboqs` is reserved for host-side conformance unless a board-specific footprint study justifies more. The provider decision must record exact source licenses, third-party notices, maintenance status, entropy integration, and measured RA4M1 resource use.

## Risks / Trade-offs

- [Risk] No current Arduino board/provider may satisfy the Phase 3 capability contract. → Mitigation: ship capability discovery and deterministic unsupported diagnostics first; do not claim a board is PQC-capable.
- [Risk] The selected provider may not fit the UNO R4 RA4M1 or may have unacceptable licensing terms. → Mitigation: run a standalone footprint/benchmark spike first; keep the provider optional and do not merge it without license approval.
- [Risk] Standard Java KEM and Signature APIs are object-oriented and allocation-heavy. → Mitigation: define only the subset that maps to fixed buffers and provider handles, and test allocation behavior on board-side examples.
- [Risk] Native provider APIs differ across boards. → Mitigation: keep adapters behind a provider SPI and require generated shims to be board-specific while the API and compiler remain board-neutral.
- [Risk] PQC API availability could be confused with PQC HTTPS. → Mitigation: separate `PQC` capabilities from `HTTPS/TLS` capabilities and document that TLS 1.2 boards remain classical for HTTPS.

## Migration Plan

1. Add API/specification and capability metadata with no enabled board provider.
2. Add host-side and linker tests for supported names, parameter sets, and unsupported-board diagnostics.
3. Add one reviewed native provider adapter only after its dependency, licensing, memory, and maintenance decision is approved.
4. Enable board capabilities one board/provider at a time and add deterministic generated-shim tests.
5. Treat hybrid HTTPS as a separate Phase 4 change; rollback is disabling the provider capability and retaining the explicit unsupported diagnostic.

## Open Questions

- Which maintained native provider is acceptable for each target, and under what license?
- Can the project accept the per-file license choices and attribution obligations of the candidate implementations, rather than only their repository-level license badges?
- Which board, if any, has enough RAM/flash and a hardware entropy source for the first provider-backed operation?
- Should Phase 3 initially expose only capability discovery, or should it include a host-only reference provider for conformance tests?
- Which exact Java 27 `KEM`, `Signature`, `KeyPair`, and key-encoding methods can be represented without hidden board allocation?
