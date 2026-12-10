# HTTP server lifecycle optimizations

## Why

The first transport foundation removed avoidable polling and added bounded
response buffering. The next measured bottleneck is connection churn: every
request currently closes its socket, while route dispatch still scans contexts
in arbitrary registration order. The parser also needs a hard header bound.

## Scope

- Reuse HTTP/1.1 connections when response framing is known.
- Preserve explicit `Connection: close` and close unknown-length responses.
- Reuse the active transport handle across requests on plain HTTP and HTTPS
  transports.
- Bound request-header parsing and retain the existing request-body limit.
- Keep contexts sorted by descending prefix length so dispatch can stop at the
  first matching prefix while preserving longest-prefix semantics.

## Out of scope

Multiple simultaneous handler executions, static-resource packaging, TLS
session tickets, and board-specific TCP socket-buffer controls require separate
transport contracts and measurements.

## Acceptance

- Generated shims pass compiler and Arduino toolchain verification.
- HTTP/1.1 known-length responses advertise and reuse keep-alive connections.
- Explicit close and unknown-length responses terminate the connection.
- Oversized request headers are rejected before reaching a handler.
- UNO R4 serial counters and repeated requests confirm the lifecycle behavior.
