## ADDED Requirements

### Requirement: Bounded ML-KEM HTTP exchange

The system SHALL support an application-layer ML-KEM-512 exchange over the existing HTTP client/server APIs using exact-size caller-owned buffers.

#### Scenario: Client encapsulates for a provisioned server key
- **WHEN** a client supplies an 800-byte ML-KEM-512 public key and correctly sized output buffers
- **THEN** it SHALL produce a 768-byte ciphertext and 32-byte shared secret, or return a non-success status without sending a partial message

#### Scenario: Server decapsulates an exact ciphertext
- **WHEN** the server receives exactly 768 ciphertext bytes for the active session
- **THEN** it SHALL decapsulate into a 32-byte shared secret and report success only when the provider succeeds

#### Scenario: Server rejects malformed ciphertext
- **WHEN** the request body is shorter or longer than 768 bytes
- **THEN** the server SHALL reject it with a generic client-visible error and SHALL not invoke decapsulation on a partial buffer

### Requirement: Public-key authentication boundary

The system SHALL keep public-key authentication separate from ML-KEM mechanics and SHALL NOT treat plain HTTP or ML-KEM availability as authentication.

#### Scenario: Production client uses authenticated transport
- **WHEN** a client establishes a session in production
- **THEN** it SHALL use HTTPS with certificate/SPKI pinning or an explicitly provisioned public key before encapsulating

#### Scenario: Diagnostic loopback uses plain HTTP
- **WHEN** the UNO R4 loopback example uses plain HTTP
- **THEN** it SHALL identify the exchange as diagnostic-only and SHALL not claim payload confidentiality or PQC TLS

### Requirement: Combined HTTP and ML-KEM verification

The project SHALL verify the combined path at host, generated-shim, and UNO R4 hardware levels.

#### Scenario: Generated program links all combined operations
- **WHEN** a UNO R4 program reaches HTTP client, HTTP server, and ML-KEM operations
- **THEN** generated assembly and C++ shim validation SHALL include all required transports and provider symbols

#### Scenario: UNO R4 loopback completes
- **WHEN** the loopback example starts its server and sends its ciphertext request
- **THEN** serial output SHALL report successful key generation, encapsulation, decapsulation, and matching shared secrets
