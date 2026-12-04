## Why

Juno now exposes standalone ML-KEM on the UNO R4, and its HTTP client can already make classical HTTPS requests, but there is no tested application-layer protocol that combines them. A bounded, authenticated ML-KEM exchange will let a board establish an application secret over the existing HTTPS channel without falsely claiming that the board's native TLS stack is post-quantum.

## What Changes

- Add a small board-side application-layer ML-KEM session API using caller-owned buffers.
- Define an explicit request/response framing for ML-KEM-512 public keys, ciphertexts, and shared-secret confirmation.
- Require the ML-KEM public key to be authenticated by the existing HTTPS channel or an explicitly pinned value; plain HTTP is diagnostic-only.
- Add a UNO R4 example server endpoint that can be exercised with `curl` and an external client procedure that performs the ML-KEM exchange over HTTPS.
- Add host-side protocol tests, generated-shim tests, and an end-to-end board verification procedure.
- Keep native hybrid TLS negotiation out of scope; the existing HTTPS/TLS capability remains classical.

## Capabilities

### New Capabilities

- `application-layer-mlkem-http`: Authenticated application-layer ML-KEM-512 exchange carried over the existing HTTP/HTTPS APIs.

### Modified Capabilities

- None.

## Impact

- `juno-api`: new bounded protocol/session types and validation rules.
- `juno-examples`: UNO R4 server/client examples and board smoke-test output.
- `juno-compiler`: reachability and generated-shim tests for the combined HTTP and ML-KEM path.
- Documentation: protocol framing, authentication requirements, and explicit non-PQC-TLS limitations.
- No new Maven dependencies or native TLS changes.
