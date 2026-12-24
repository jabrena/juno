#!/usr/bin/env bash
# Usage: run-simavr.sh <firmware .hex or .elf> <time limit in seconds>
# Runs an UNO R3 (ATmega328P at 16 MHz) program on simavr, which simulates it cycle by cycle, and copies its UART to
# stdout until the benchmark's last line of a round ("gpio-frequency"). The program's own millis()/micros() count
# simulated cycles, so the times are the board's, not the host's.
set -eu
firmware="$1"
limit="$2"
idle="${BENCHMARK_IDLE_LIMIT:-600}"
work="$(mktemp -d)"
mkfifo "$work/uart"
timeout -k 5 "$limit" simavr -m atmega328p -f 16000000 "$firmware" >"$work/uart" 2>&1 &
simulator=$!
status=1
reboots=0
reason="no complete round within ${limit} s"
# A silent emulator or a boot loop fails at once instead of holding the job until the limit.
while true; do
    rc=0
    IFS= read -r -t "$idle" line || rc=$?
    if [ "$rc" -ne 0 ]; then
        # Above 128: the read timed out; otherwise the emulator closed its output.
        if [ "$rc" -gt 128 ]; then reason="no UART output for ${idle} s"; fi
        break
    fi
    printf '%s\n' "$line"
    case "$line" in
        *gpio-frequency*)
            status=0
            break
            ;;
        *Rebooting...*)
            reboots=$((reboots + 1))
            if [ "$reboots" -ge 3 ]; then
                reason="boot loop (${reboots} reboots)"
                break
            fi
            ;;
    esac
done <"$work/uart"
kill "$simulator" 2>/dev/null || true
wait "$simulator" 2>/dev/null || true
rm -rf "$work"
if [ "$status" -ne 0 ]; then
    echo "run-simavr.sh: $reason" >&2
fi
exit "$status"
