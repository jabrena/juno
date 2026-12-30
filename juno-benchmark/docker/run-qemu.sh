#!/usr/bin/env bash
# Usage: run-qemu.sh <board id> <flash image> <time limit in seconds>
# Boots the flash image on the board's Espressif QEMU machine and copies its UART to stdout until the benchmark's
# last line of a round ("gpio-frequency", or "gpio-toggle unsupported"), then stops QEMU. Exits 1 if the limit expires
# first. The timer-group watchdog is disabled: a benchmark loop never feeds it.
set -eu
. /benchmark/boards.sh
board_settings "$1"
flash="$2"
limit="$3"
idle="${BENCHMARK_IDLE_LIMIT:-600}"
work="$(mktemp -d)"
# Each run gets its own copy: QEMU writes to the flash image while the guest boots.
cp "$flash" "$work/flash.bin"
mkfifo "$work/uart"
# QEMU_ARGS is unquoted on purpose: it splits into its own arguments, or none.
# shellcheck disable=SC2086
timeout -k 5 "$limit" "$EMULATOR" -nographic -machine "$MACHINE" $QEMU_ARGS \
    -global driver=$TIMER,property=wdt_disable,value=true \
    -drive file="$work/flash.bin",if=mtd,format=raw >"$work/uart" 2>&1 &
qemu=$!
status=1
reboots=0
reason="no complete round within ${limit} s"
# A silent emulator or a boot loop fails at once instead of holding the job until the limit.
while true; do
    rc=0
    IFS= read -r -t "$idle" line || rc=$?
    if [ "$rc" -ne 0 ]; then
        # Above 128: the read timed out; otherwise the emulator closed its output.
        if [ "$rc" -gt 128 ]; then
            reason="no UART output for ${idle} s"
        else
            # timeout exits with 124 when the limit expired; anything else is the emulator's own end, such as a crash.
            exited=0
            wait "$qemu" || exited=$?
            if [ "$exited" -ne 124 ]; then
                reason="the emulator exited with status ${exited} before a complete round"
            fi
        fi
        break
    fi
    printf '%s\n' "$line"
    case "$line" in
        *gpio-frequency*|*'gpio-toggle unsupported'*)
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
        # The second-stage bootloader rejected the image and resets for ever, without a "Rebooting..." line.
        *'No bootable app partitions'*)
            reason="the bootloader found no bootable app"
            break
            ;;
    esac
done <"$work/uart"
kill "$qemu" 2>/dev/null || true
wait "$qemu" 2>/dev/null || true
rm -rf "$work"
if [ "$status" -ne 0 ]; then
    echo "run-qemu.sh: $reason" >&2
fi
exit "$status"
