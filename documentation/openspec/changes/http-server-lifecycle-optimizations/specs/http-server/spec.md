# HTTP server lifecycle

## ADDED Requirements

### Requirement: bounded longest-prefix dispatch

The server MUST retain contexts in descending path-prefix length and dispatch
the first matching prefix.

#### Scenario: nested route

- Given `/`, `/api`, and `/api/led` are registered
- When `/api/led/state` is dispatched
- Then the `/api/led` handler is selected first

### Requirement: framed HTTP/1.1 keep-alive

Known-length HTTP/1.1 responses MUST be reusable unless the request explicitly
asks for connection close. Unknown-length responses MUST close the connection.

#### Scenario: repeated request

- Given two HTTP/1.1 requests arrive on one TCP connection
- When both responses have known lengths
- Then both are served with `Connection: keep-alive`

### Requirement: bounded headers

Requests exceeding 2048 header bytes MUST be rejected before handler dispatch.

#### Scenario: oversized header

- Given a request contains more than 2048 header bytes
- When the parser reaches the bound
- Then it closes the connection without invoking the handler
