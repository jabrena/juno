## ADDED Requirements

### Requirement: ML-DSA and SLH-DSA signature API contract

The system SHALL expose constrained, standard-shaped Signature contracts for ML-DSA and SLH-DSA signing and verification only when a reviewed native provider advertises the selected algorithm and parameter set.

#### Scenario: Supported provider signs and verifies

- **WHEN** a program selects an enabled signature algorithm and supplies valid caller-owned message and signature buffers
- **THEN** the provider SHALL sign and verify using the standardized encoding and SHALL return a deterministic success or failure result

#### Scenario: Unsupported signature algorithm is selected

- **WHEN** a program selects ML-DSA or SLH-DSA without an enabled provider or parameter set
- **THEN** compilation or linking SHALL fail with a deterministic diagnostic naming the board, algorithm, and parameter set

#### Scenario: Signature API is used for device identity

- **WHEN** a program uses a PQC signature API without secure key storage
- **THEN** the system SHALL not imply secure device identity and SHALL report key-storage limitations explicitly
