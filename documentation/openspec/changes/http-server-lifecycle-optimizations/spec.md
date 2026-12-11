# Specification

## Requirement: bounded longest-prefix dispatch

The server MUST retain contexts in descending path-prefix length and MUST
dispatch the first matching prefix.

### Scenario: nested routes

- Given `/`, `/api`, and `/api/led` are registered
- When `/api/led/state` is dispatched
- Then the `/api/led` handler is selected without scanning less-specific routes

## Requirement: framed HTTP/1.1 keep-alive

The response transport MUST reuse an HTTP/1.1 client when the request does not
request close and the response has a known frame length.

### Scenario: two requests on one client

- Given two HTTP/1.1 requests arrive on one TCP connection
- When both handlers send known-length responses
- Then both responses advertise `Connection: keep-alive` and are served

### Scenario: explicit close

- Given a request contains `Connection: close`
- When its response is sent
- Then the response advertises close and the client is released

## Requirement: bounded headers

The parser MUST reject a request after 2048 header bytes before invoking its
handler.

## Requirement: bounded listener backlog

The HTTP and HTTPS server factories MUST reject negative backlog values and
MUST normalize zero to the project default. The compiler MUST preserve the
normalized value through the native intrinsic boundary. A transport MUST
apply the value when its board SDK exposes a bounded listener configuration;
otherwise it MUST retain the board SDK's documented default without creating
an unbounded queue.

### Scenario: configured backlog

- Given an HTTP or HTTPS server is created with backlog `8`
- When the server starts on ESP32 or RP2350
- Then the generated transport configures a listener limit derived from `8`

### Scenario: unsupported board configuration

- Given an HTTP or HTTPS server is created with backlog `8`
- When the server starts on UNO R4 WiFiS3
- Then the transport starts successfully using the modem-managed listener
  default because WiFiS3 has no backlog overload

### Scenario: invalid backlog

- Given a server is created with backlog `-1`
- When the factory validates its arguments
- Then it throws `IllegalArgumentException` before starting the listener

## Requirement: bulk static responses

The response stream MUST preserve the existing bounded staging buffer for
partial writes and MUST write a large caller-owned byte range directly to the
client when the staging buffer is empty. The direct path MUST report a failed
write as an I/O failure and MUST not allocate a second payload buffer.

### Scenario: large static payload

- Given a response writes a byte array at least as large as the response buffer
- When the response buffer is empty
- Then the transport sends the caller-owned range through one bulk client write
  without copying it into the staging buffer
