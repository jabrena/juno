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
