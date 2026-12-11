# Design

The request parser records HTTP/1.1 and a bounded `Connection: close` marker.
The response shim enables keep-alive only when the request permits it and the
response has a framing length (`Content-Length` or the no-body `-1` form).
Unknown-length responses continue to use connection-close framing.

The transport's active client is returned for the next accept operation while
it remains connected. The parser waits longer for a reused idle connection,
while newly accepted silent connections retain the shorter spare-connection
timeout.

Route registration inserts contexts by descending prefix length. New contexts
with an equal length remain first, matching the prior latest-registration tie
behavior; dispatch returns immediately on the first prefix match.

All state remains static and bounded in the generated board shim. No Java heap
allocation is introduced in the request loop.

The public factory normalizes zero to the project default and rejects negative
values. ESP32 maps the requested value to the WiFiServer `max_clients`
constructor, and RP2350 maps it to the WiFiServer `begin` backlog parameter;
both clamp the value to the transport's bounded range. WiFiS3 on UNO R4 does
not expose a backlog overload, so its transport accepts the compiler argument
but delegates to the modem-managed listener default.

Response byte-array writes already arrive at the runtime through the socket
stream's bulk hook. When the fixed response buffer is empty and the remaining
payload is at least one buffer wide, the runtime writes that caller-owned range
directly to the client. Smaller or partial writes retain the fixed staging
buffer, keeping memory bounded.
