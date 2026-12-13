# Design

The Renesas runtime keeps `WiFiServer` in placement-new storage and a single
`WiFiClient` as the active connection. After response completion,
`juno_http_server_release()` stops the handle and assigns a fresh default
`WiFiClient`, preventing a later `available()` call from observing a closed
modem-side handle.

The Java server remains single-connection and keeps a 10 ms idle backoff. The
successful-request path has no Java delay so throughput is not capped by the
old unconditional polling delay.

The response stream keeps its fixed 512-byte buffer. Bulk socket-stream writes
copy chunks with `memcpy`; no new Java allocation or public API is introduced.

The benchmark example uses caller-owned/static byte arrays and reports counters
over serial. It is a diagnostic fixture, not a production HTTP API.
