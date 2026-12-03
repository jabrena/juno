## ADDED Requirements

### Requirement: Explicit PQC provider capability metadata

The compiler SHALL expose provider capabilities for algorithm, parameter set, operation, key/ciphertext/signature limits, entropy requirements, and board support independently from TLS capabilities.

#### Scenario: Capability report describes an available provider

- **WHEN** a board has an approved native PQC provider
- **THEN** the report SHALL identify the provider, supported algorithms and parameter sets, supported operations, and relevant memory or buffer limits

#### Scenario: No board provider exists

- **WHEN** no approved provider is available for a board
- **THEN** the report SHALL mark PQC operations unsupported and SHALL not infer support from TLS 1.2 or TLS 1.3 status

#### Scenario: Provider is unavailable at link time

- **WHEN** a reachable program requests a provider capability not present on its target board
- **THEN** the linker SHALL reject the program before code generation and SHALL name the missing capability

#### Scenario: HTTPS support is reported alongside PQC support

- **WHEN** a report contains both PQC and HTTPS data
- **THEN** it SHALL keep PQC provider capabilities separate from TLS protocol capabilities and SHALL identify current TLS 1.2-only HTTPS as non-PQC
