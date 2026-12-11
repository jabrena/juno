#!/usr/bin/env bash
set -euo pipefail

host="${1:?usage: $0 <board-ip>}"
url="http://${host}/status"

echo "Checking a valid request before malformed traffic"
curl --fail --silent --show-error --http1.1 "$url" | grep -Fx 'benchmark alive'

echo "Sending incomplete request line"
printf 'GET /status HTTP/1.1\r\nHost: board\r\n' | nc -w 2 "$host" 80 >/dev/null || true

echo "Sending incomplete headers"
printf 'GET /status HTTP/1.1\r\nHost: board\r\nConnection: close\r\n' | nc -w 2 "$host" 80 >/dev/null || true

echo "Sending truncated request body"
printf 'POST /status HTTP/1.1\r\nHost: board\r\nContent-Length: 9\r\nConnection: close\r\n\r\n{}' \
  | nc -w 2 "$host" 80 >/dev/null || true

echo "Checking that the worker still serves a valid request"
curl --fail --silent --show-error --http1.1 "$url" | grep -Fx 'benchmark alive'
echo "HTTP malformed/incomplete board smoke test passed"
