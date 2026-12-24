#!/bin/sh
# Usage: run-qemu.sh <board id> <flash image> <time limit in seconds>
# Boots the flash image on the board's Espressif QEMU machine and copies its UART to stdout until the benchmark's
# last line of a round ("gpio-frequency", or "gpio-toggle unsupported"), then stops QEMU. Exits 1 if the limit expires
# first. The timer-group watchdog is disabled: a benchmark loop never feeds it.
set -eu
. /benchmark/boards.sh
board_settings "$1"
flash="$2"
limit="$3"
work="$(mktemp -d)"
# Each run gets its own copy: QEMU writes to the flash image while the guest boots.
cp "$flash" "$work/flash.bin"
mkfifo "$work/uart"
# QEMU_ARGS is unquoted on purpose: it splits into its own arguments, or none.
# shellcheck disable=SC2086
timeout -k 5 "$limit" qemu-system-xtensa -nographic -machine "$MACHINE" $QEMU_ARGS \
    -global driver=$TIMER,property=wdt_disable,value=true \
    -drive file="$work/flash.bin",if=mtd,format=raw >"$work/uart" 2>&1 &
qemu=$!
status=1
while IFS= read -r line; do
    printf '%s\n' "$line"
    case "$line" in
        *gpio-frequency*|*'gpio-toggle unsupported'*)
            status=0
            break
            ;;
    esac
done <"$work/uart"
kill "$qemu" 2>/dev/null || true
wait "$qemu" 2>/dev/null || true
rm -rf "$work"
if [ "$status" -ne 0 ]; then
    echo "run-qemu.sh: no complete round within ${limit} s" >&2
fi
exit "$status"
