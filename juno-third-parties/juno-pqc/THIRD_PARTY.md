# Third-party source inventory

This inventory records the source revisions used for the initial UNO R4
feasibility spike. It is part of the reproducibility and license review for
the future provider adapter.

| Component | Upstream revision | Upstream source | License |
| --- | --- | --- | --- |
| `mlkem-native` | `4455f8d4f6a128afd1d19e2e9e66993f450bde03` | <https://github.com/pq-code-package/mlkem-native> | Apache-2.0 OR ISC OR MIT, per file |
| `mldsa-native` | `9c64c0f20528aa0393b374c0ed4e992aadf52219` | <https://github.com/pq-code-package/mldsa-native> | Apache-2.0 OR ISC OR MIT, per file |

The source snapshots under `native/` contain only the provider library source
trees. Test-only code, examples, documentation, and generated binaries were
not imported. The snapshots retain upstream platform-specific implementation
files, although the UNO R4 build selects only the portable C path.

The license texts are preserved in:

- [`LICENSE-mlkem-native`](LICENSE-mlkem-native)
- [`LICENSE-mldsa-native`](LICENSE-mldsa-native)
- [`NOTICE`](NOTICE)

The inventory must be updated whenever either revision changes. A future
adapter change must also identify the exact source files compiled into each
board image and retain their SPDX/license notices.
