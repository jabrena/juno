#!/bin/sh
# Usage: run-qemu.sh <flash image> <time limit in seconds> [extra QEMU arguments...]
# Boots the flash image on Espressif's QEMU ESP32-S3 machine and copies its UART to stdout until the benchmark's last
# line of a round ("gpio-frequency"), then stops QEMU. Exits 1 if the limit expires first. The timer-group watchdog is
# disabled: a benchmark loop never feeds it.
set -eu
flash="$1"
limit="$2"
shift 2
work="$(mktemp -d)"
# Each run gets its own copy: QEMU writes to the flash image while the guest boots.
cp "$flash" "$work/flash.bin"
mkfifo "$work/uart"
timeout -k 5 "$limit" qemu-system-xtensa -nographic -machine esp32s3 "$@" \
    -global driver=timer.esp32s3.timg,property=wdt_disable,value=true \
    -drive file="$work/flash.bin",if=mtd,format=raw >"$work/uart" 2>&1 &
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
    echo "run-qemu.sh: no complete round within ${limit} s" >&2
fi
exit "$status"
