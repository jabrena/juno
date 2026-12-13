# HTTP transport foundation

## Source and derivation

Derived from the maintainer-provided HTTP server performance roadmap in
`/Users/jabrena/.codex/attachments/cdfe7cb8-4729-4f8d-8c92-1b8ed3168cd0/Pasted text.txt`,
the current Juno HTTP implementation, and UNO R4 hardware benchmark evidence.
The roadmap is the requirements source; repository code and board tests determine
the implementation details.

## Why

The server now avoids the old 10 ms delay after successful requests and buffers
response ranges in native code, but the UNO R4 still resets roughly 10–22% of
sequential connections. The native Renesas transport retains a static
`WiFiClient` handle and does not clear it after a response.

## Scope

- Make the Renesas client lifecycle explicit and reusable.
- Preserve bounded memory and the existing single-connection API.
- Add repeatable benchmark evidence for plaintext, bulk and status responses.
- Define backlog behavior without promising unsupported concurrency.
- Keep compiler-generated shims deterministic.

## Out of scope

Incremental parsing, concurrent connections, keep-alive, static-resource
optimization and TLS session reuse are later changes because they require a new
transport contract.

## Acceptance

- Generated UNO R4 shim clears the closed client handle after every response.
- Project compiler and examples tests pass.
- The benchmark example compiles and flashes to the UNO R4.
- Serial monitoring shows stable heartbeats and request counters.
- A 100-request run records success/failure counts for all benchmark endpoints.
