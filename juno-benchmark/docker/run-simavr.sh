#!/bin/sh
# Usage: run-simavr.sh <firmware .hex or .elf> <time limit in seconds>
# Runs an UNO R3 (ATmega328P at 16 MHz) program on simavr, which simulates it cycle by cycle, and copies its UART to
# stdout until the benchmark's last line of a round ("gpio-frequency"). The program's own millis()/micros() count
# simulated cycles, so the times are the board's, not the host's.
set -eu
firmware="$1"
limit="$2"
work="$(mktemp -d)"
mkfifo "$work/uart"
timeout -k 5 "$limit" simavr -m atmega328p -f 16000000 "$firmware" >"$work/uart" 2>&1 &
simulator=$!
status=1
while IFS= read -r line; do
    printf '%s\n' "$line"
    case "$line" in
        *gpio-frequency*)
            status=0
            break
            ;;
    esac
done <"$work/uart"
kill "$simulator" 2>/dev/null || true
wait "$simulator" 2>/dev/null || true
rm -rf "$work"
if [ "$status" -ne 0 ]; then
    echo "run-simavr.sh: no complete round within ${limit} s" >&2
fi
exit "$status"
