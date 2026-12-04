## Context

Juno exposes ML-KEM-512 as a standalone, caller-buffered operation and exposes JDK-shaped HTTP client/server APIs. The UNO R4's Wi-Fi TLS implementation remains classical TLS, so ML-KEM cannot be inserted into its native TLS handshake from Java. The integration therefore establishes an application-layer secret over an existing HTTPS channel; a diagnostic HTTP loopback may exercise the mechanics but is not a secure deployment mode.

## Goals / Non-Goals

**Goals:**

- Provide a bounded ML-KEM-512 request/response exchange that uses the existing HTTP APIs.
- Keep public-key authentication explicit: production clients use HTTPS with certificate/SPKI pinning or an out-of-band pinned public key.
- Use fixed caller-owned buffers and deterministic validation for the 800-byte public key, 768-byte ciphertext, and 32-byte shared secret.
- Exercise the combined path on the UNO R4 with a loopback example and observable serial/curl results.

**Non-Goals:**

- Modifying or claiming to modify native TLS negotiation.
- Encrypting application payloads: the current API has no approved AEAD/KDF contract; this change establishes a secret only.
- Accepting variable-size, unauthenticated, or silently truncated KEM messages.
- Adding Maven dependencies or a new native provider.

## Decisions

- **Use a binary POST body for ciphertext.** The ciphertext is exactly 768 bytes, avoiding oversized HTTP headers and lossy text encodings. The server rejects every other length.
- **Provision the server public key out of band.** A client must not trust a public key fetched over plain HTTP. The example uses an in-process key for loopback; production documentation requires HTTPS/SPKI pinning or a separately pinned key.
- **Expose protocol behavior through a small final board-side type.** The type owns no hidden collections and receives all key/ciphertext/secret buffers from its caller. It delegates cryptographic operations to the existing `KEM` API.
- **Return generic protocol statuses.** Malformed ciphertext and failed decapsulation return a generic client-visible error; key material and provider diagnostics never enter HTTP responses or serial logs.
- **Keep the test layers separate.** Host tests validate framing and length checks, compiler tests validate combined reachability and generated shims, and the UNO R4 example validates the provider plus HTTP transport in hardware.

## Risks / Trade-offs

- [Risk] A KEM shared secret alone does not encrypt or authenticate application data. → Mitigation: document this as key establishment only and defer payload protection until a reviewed KDF/AEAD API exists.
- [Risk] Plain HTTP permits public-key replacement and active MITM. → Mitigation: mark loopback/plain HTTP diagnostic-only and require HTTPS pinning or out-of-band provisioning in production.
- [Risk] The combined server/client example is close to UNO R4 memory limits. → Mitigation: use explicit `Xmx`/`Xss` settings, compile with the real Arduino toolchain, and keep buffers single-use and caller-owned.
- [Risk] A board reset loses an ephemeral server key. → Mitigation: generate a fresh key per session and require clients to establish a new session after reconnecting.
