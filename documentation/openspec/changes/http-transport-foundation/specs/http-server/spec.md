# HTTP server transport

## ADDED Requirements

### Requirement: clear the Renesas active client

The Renesas HTTP transport MUST stop and clear its static active client after a
response or aborted request before accepting another connection.

#### Scenario: response completes

- Given a request has been accepted by the UNO R4 transport
- When the response closes
- Then the active client is stopped and replaced with a fresh client handle

#### Scenario: incomplete request

- Given request parsing aborts because the peer disconnects or times out
- When the parser releases the connection
- Then the next accept attempt starts without the previous client handle

### Requirement: bounded bulk response buffering

The response transport MUST copy a byte range into the fixed response buffer in
chunks and flush only when the buffer is full or the response closes.

#### Scenario: bulk response exceeds available capacity

- Given a response body is larger than the remaining 512-byte buffer space
- When the body is written
- Then the current buffer is flushed and the remaining range is copied without
  allocating a second response buffer

### Requirement: benchmark evidence

The project MUST provide a UNO R4 benchmark fixture with plaintext, bulk and
status endpoints and serial request counters.

#### Scenario: benchmark fixture runs on hardware

- Given the benchmark fixture is compiled for the UNO R4 WiFi
- When it is flashed and monitored over USB
- Then it reports heartbeat and endpoint counters over serial
