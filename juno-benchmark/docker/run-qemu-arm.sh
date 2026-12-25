#!/usr/bin/env bash
# Usage: run-qemu-arm.sh <board id> <firmware .elf> <time limit in seconds>
# Runs a sketch built for the emulated Arduino platform on the QEMU machine with the board's Cortex-M CPU and copies its
# UART to stdout until the benchmark's last line of a round ("gpio-frequency"), then stops QEMU. Exits 1 if the limit
# expires or the program ends (a panic or a fault stops the machine) first.
#
# -icount advances the clock the program reads by 16 ns per instruction, as in the conformance harness. The times are
# therefore the same on every run and host, and count the instructions a workload executes, not the board's speed.
set -eu
. /benchmark/boards.sh
board_settings "$1"
firmware="$2"
limit="$3"
work="$(mktemp -d)"
mkfifo "$work/uart"
timeout -k 5 "$limit" qemu-system-arm -M "$MACHINE" -display none -monitor none -serial stdio \
    -icount shift=4,align=off,sleep=off -semihosting-config enable=on,target=native \
    -kernel "$firmware" </dev/null >"$work/uart" 2>&1 &
qemu=$!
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
kill "$qemu" 2>/dev/null || true
wait "$qemu" 2>/dev/null || true
rm -rf "$work"
if [ "$status" -ne 0 ]; then
    echo "run-qemu-arm.sh: no complete round within ${limit} s, or the program stopped" >&2
fi
exit "$status"
