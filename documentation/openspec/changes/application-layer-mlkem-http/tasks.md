## 1. Protocol API

- [x] 1.1 Add a zero-allocation board-side ML-KEM HTTP exchange type with exact-size buffer validation and generic status results.
- [x] 1.2 Add host-side unit tests for successful encapsulation/decapsulation boundaries and malformed ciphertext rejection using the existing provider test seams.

## 2. HTTP examples

- [x] 2.1 Add a UNO R4 loopback example that starts `HttpServer`, generates an ML-KEM key pair, accepts an ML-KEM ciphertext from an external client, and reports the shared-secret match.
- [x] 2.2 Add a diagnostic `/pqc/status` endpoint and document `curl` usage plus the plain-HTTP/non-PQC-TLS warning.

## 3. Compiler and toolchain verification

- [x] 3.1 Extend generated-shim tests to assert ML-KEM, HTTP client, and HTTP server symbols are emitted together for UNO R4.
- [x] 3.2 Compile the loopback example with `arduino-cli` and resolve UNO R4 memory settings without adding dependencies.

## 4. Documentation and hardware validation

- [x] 4.1 Document authenticated HTTPS/SPKI-pinning requirements and state that the exchange establishes a secret but does not encrypt payloads.
- [x] 4.2 Flash the UNO R4, run the serial exchange, and verify the status endpoint with `curl` and the required monitor capture.
