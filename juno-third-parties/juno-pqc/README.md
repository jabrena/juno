# Juno PQC native providers

This module contains the pinned portable-C source needed for the planned UNO R4
native-provider integration. It is intentionally a Maven `pom` module: the
source is compiled by the board toolchain, not by `javac`, and it is not yet a
Juno API or compiler dependency.

## Included providers

- `native/mlkem-native/` — ML-KEM, FIPS 203.
- `native/mldsa-native/` — ML-DSA, FIPS 204.

Only the provider library source trees are vendored. Upstream tests, examples,
and binaries are not included. The snapshots retain upstream platform-specific
files for source provenance, but the UNO R4 build selects the portable C path.
The provider adapter, entropy hook, and generated Juno shim will be added only
after the standalone integration is reviewed.

## Reproducibility

The exact upstream revisions and source URLs are recorded in
[`THIRD_PARTY.md`](THIRD_PARTY.md). Do not update either provider by replacing
files in place; update the recorded revision, license inventory, and footprint
evidence together.

The first supported board target is the Arduino UNO R4 WiFi RA4M1. The source
must be built with the portable C backend and caller-owned buffers. Board
randomness must come from a reviewed hardware entropy path; deterministic test
seeds are not suitable for production operations.

## Current evidence

The standalone UNO R4 experiments passed on 2026-12-04:

| Provider and parameter set | Flash | Global SRAM | Operation result |
| --- | ---: | ---: | --- |
| ML-KEM-512 | 62,984 bytes | 10,100 bytes | Key generation, encapsulation, and decapsulation passed |
| ML-DSA-44 | 65,708 bytes | 13,124 bytes | Key generation, signing, and verification passed |

These measurements used deterministic test inputs and prove toolchain and
footprint feasibility only. They do not prove production entropy, side-channel
resistance on the board, secure key storage, or PQC HTTPS support.

## License handling

The vendored provider sources retain their per-file SPDX identifiers. The
upstream license texts are preserved as
[`LICENSE-mlkem-native`](LICENSE-mlkem-native) and
[`LICENSE-mldsa-native`](LICENSE-mldsa-native). Before redistribution, review
the exact files selected by the board build and include the corresponding
notices.
