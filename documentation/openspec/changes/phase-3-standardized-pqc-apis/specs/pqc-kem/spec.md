## ADDED Requirements

### Requirement: ML-KEM API contract

The system SHALL expose a constrained, standard-shaped KEM contract for ML-KEM key generation, encapsulation, and decapsulation without claiming HTTPS or TLS support.

#### Scenario: Supported provider performs an ML-KEM operation

- **WHEN** a program selects an enabled ML-KEM parameter set and supplies valid caller-owned output buffers
- **THEN** the provider SHALL produce or consume the standardized key, ciphertext, and shared-secret encodings without hidden per-operation collections or streams

#### Scenario: Unsupported ML-KEM provider is selected

- **WHEN** a program selects ML-KEM on a board without an enabled provider or parameter set
- **THEN** compilation or linking SHALL fail with a deterministic diagnostic naming the board, algorithm, and parameter set

#### Scenario: ML-KEM is used with HTTPS

- **WHEN** a program uses the ML-KEM API while the board HTTPS stack is TLS 1.2-only
- **THEN** the system SHALL continue to report HTTPS as classical TLS and SHALL NOT imply that the KEM changes the HTTPS handshake
