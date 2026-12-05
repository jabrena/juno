---
title: "Security"
description: "How Juno protects credentials, validates certificates and uses TLS on embedded boards."
layout: page
---

Juno's security features combine board-side TLS, certificate validation, network time synchronisation and a common
`SecretStore` API. The Java program keeps the same shape across boards, while the compiler selects the board's native
transport and credential store.

## TLS

Transport Layer Security (TLS) protects the connection after a program opens a TCP socket. It authenticates the peer,
negotiates cryptographic algorithms and encrypts the application data. Juno does not implement a TLS stack in Java:
the board core, Wi-Fi coprocessor or Mbed TLS supplies it, so the protocol ceiling is board- and firmware-dependent.

| Board family | TLS 1.2 baseline | TLS 1.3 status |
|---|---|---|
| UNO R4 WiFi | Coprocessor TLS client | Requires coprocessor firmware and a successful TLS 1.3-only probe; firmware installation alone is not proof |
| Nano ESP32 | ESP32 TLS client | Current stock Arduino/Espressif stacks tested by Juno do not negotiate TLS 1.3-only endpoints |
| M5Stack Cardputer | ESP32 TLS client | Current hardware probe: TLS 1.3-only request failed after Wi-Fi and SNTP succeeded |
| AI Thinker ESP32-CAM | ESP32 TLS client | Current hardware probe: TLS 1.3-only request failed after Wi-Fi and SNTP succeeded |
| Raspberry Pi Pico 2 W | Arduino-Pico secure client | Verify with the board probe; the standard secure client currently exposes TLS 1.2 as its maximum |
| Portenta H7 | Mbed TLS | The bundled configuration enables TLS 1.2; TLS 1.3 is not enabled in the standard core |

The current result for an ESP32 board should be described as **TLS 1.2 only** only after the TLS 1.2 probe also succeeds.
It should not be inferred from a failed TLS 1.3 request alone: Wi-Fi, DNS, certificate roots and the board clock must
also be working. The [`JdkHttpsTls13`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpsTls13.java)
example tests a TLS 1.2-only endpoint and a TLS 1.3-only endpoint, then prints the board name and the highest accepted
protocol.

## HTTPS

The [`java.net.http` client](../../api/internet/httpclient) uses TLS to support HTTPS on every Juno Wi-Fi board.
HTTPS is not available on the UNO R3 because it has no radio. The same client API is used for HTTP and HTTPS; changing
the URI scheme changes the transport security requirement.

## Compiler CBOM

Juno's compiler writes a deterministic `<Main>.cbom.json` beside the generated sketch. It is a versioned CycloneDX
1.6-compatible CBOM containing the HTTP and HTTPS operations reachable at link time, the HTTP client features in use,
and explicit `unknown` values where the compiler cannot prove a TLS implementation or trust property. The CBOM is
link-time evidence; it does not claim that a board, certificate chain or remote server will complete a connection.

## Certificate validation and time

Juno's HTTPS client validates the server certificate against the board runtime's trusted roots. Certificate validity
dates cannot be checked reliably until the board has a correct clock, so the HTTPS and TLS email paths synchronise
time over SNTP before making a verified connection. A failed request can therefore indicate a missing SNTP response,
an invalid certificate chain, an unavailable root, DNS failure or unsupported TLS—not only an expired certificate.

Do not disable certificate validation to make a connection succeed. Fix the clock, trust roots, hostname or board TLS
configuration instead.

Custom trust material is checked at the native boundary before it replaces the active trust store. It must contain at
least one complete PEM certificate, and malformed or truncated material is rejected without discarding the previous
trust configuration. The ESP32 root bundle is pinned by SHA-256 in the compiler and its identity is included in each
generated CBOM. Rotate a private CA by building a new `SSLContext` with the new anchor, testing it, and only then
removing the old anchor in a later firmware release.

TLS runtimes also keep a monotonic lower bound for trustworthy time. A clock rollback cannot make an expired certificate
acceptable again, and native clients expose stable categories for invalid time, invalid trust, untrusted roots,
certificate validity failures, handshake failures and SPKI pin mismatches. These diagnostics do not provide a trust-all
fallback.

Applications may add SPKI pinning with the JDK-style `SpkiPinningTrustManager`. The pins are SHA-256 digests of the
canonical DER SubjectPublicKeyInfo, encoded as base64, and are checked only after ordinary CA, hostname and date
validation. Two pins support overlap during certificate rotation. The implementation is available on the ESP32-family
and Portenta runtimes; unsupported runtimes reject a configured pin rather than silently ignoring it.

## Post-quantum cryptography

Post-quantum cryptography (PQC) is not a switch that can be enabled in the Java API. It requires the complete board
TLS stack to provide post-quantum key exchange or signatures, suitable certificate and key formats, enough RAM and
flash, and a compatible server. Hybrid TLS 1.3 negotiation is the likely transition path: a classical algorithm keeps
interoperability while a post-quantum algorithm protects against future quantum attacks.

Juno currently tracks PQC as a runtime and firmware capability rather than a general HTTPS feature. The UNO R4 WiFi
is the first supported board for an experimental, standalone ML-KEM-512 API backed by the pinned
[`mlkem-native`](https://github.com/pq-crystals/mlkem-native) provider and the RA4M1 hardware entropy source. The
allocation-free [`KEM`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/javax/crypto/KEM.java)
API currently exposes ML-KEM-512 with caller-owned buffers: an 800-byte public key, 1,632-byte private key,
768-byte ciphertext and 32-byte shared secret. It is application-level key establishment only: it does not change
the board's HTTPS implementation or negotiate post-quantum TLS. The standalone example is
[`MlKem512Exchange`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/MlKem512Exchange.java).

For an application-layer diagnostic, [`UnoR4MlKemHttpLoopback`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/UnoR4MlKemHttpLoopback.java)
starts an UNO R4 `HttpServer`, generates an ML-KEM-512 key pair and exposes `/pqc/public-key`, `/pqc/exchange` and
`/pqc/status`. After flashing it, query the diagnostic endpoint with `curl http://<board-ip>/pqc/status`. The board
uses a reduced arena and keeps the KEM operation outside the HTTP worker because the UNO R4 carrier stack is too small
for reliable native decapsulation inside a request handler. The example uses plain HTTP only to exercise the API on a
trusted local network; it does not authenticate the server, encrypt an application payload or provide PQC TLS. A real
deployment must use authenticated HTTPS (including certificate or SPKI pinning where appropriate) and an explicit,
reviewed KDF and AEAD scheme before treating the ML-KEM shared secret as application protection.

The UNO R4 integration was verified on hardware with randomized RA4M1 SCE5 entropy. ML-KEM-512 key generation,
encapsulation and decapsulation completed successfully, using 67,712 bytes of flash and 10,160 bytes of global SRAM.
The vendored ML-DSA-44 provider also passed key generation, signing and verification at the native-provider level,
but ML-DSA is not yet exposed as a Juno API. These measurements establish toolchain, entropy and footprint
feasibility; they do not establish side-channel resistance, secure key storage or PQC HTTPS support.

Other boards remain unsupported until a provider is integrated and verified for that board. The ESP32, Arduino-Pico
and Portenta cores tested so far do not expose a production-ready PQC HTTPS path. Any future support must be measured
separately from ordinary TLS 1.2 or TLS 1.3 support, because a successful TLS handshake does not prove post-quantum
protection. Follow [Issue #566](https://github.com/jabrena/juno/issues/566) for the PQC and TLS roadmap.

## Secret storage

Applications read credentials through [`SecretStore`](../../api/storage/secure-element), for example:

```java
SecretStore secrets = MCU.getSecretStore();
String ssid = secrets.getString("wifi.ssid");
String password = secrets.getString("wifi.password");
```

The backing store depends on the board:

| Board | Store | Security boundary |
|---|---|---|
| Portenta H7 | NXP SE050C2 | Hardware secure element |
| Pico 2 W | Juno TrustZone store | Access fenced by secure firmware; values are not encrypted |
| Nano ESP32, Cardputer, ESP32-CAM, UNO R4 WiFi | ESP32 NVS | Outside the firmware image, but readable from a flash dump unless flash encryption is enabled |
| UNO R3 | EEPROM | Plain-text device storage; suitable only for low-risk credentials |

Provision values over USB with `juno:secret`; do not put credentials in Java source, command-line arguments, SD cards or
the generated firmware. See the [secure-element guide](../../api/storage/secure-element) for provisioning, clearing and
the limitations of each store.

## Security test workflow

For a board with HTTPS support:

1. Provision `wifi.ssid` and `wifi.password` with `juno:secret`.
2. Run `JdkHttpsTls13` against a TLS 1.2-only and a TLS 1.3-only endpoint.
3. Set the board clock through SNTP before interpreting certificate failures.
4. Flash with `juno:flash`, then use `juno:monitor` to inspect the board's result.

TLS 1.3 support remains a board-runtime issue rather than a Java API guarantee. Track the cross-board work in
[Issue #566](https://github.com/jabrena/juno/issues/566).
