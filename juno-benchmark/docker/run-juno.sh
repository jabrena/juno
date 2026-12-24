#!/bin/sh
# Usage (inside the juno-compiler Xtensa harness image): run-juno.sh <sketch directory> <time limit in seconds>
# Builds the sketch juno:compile generated for the Nano ESP32 with the pinned arduino:esp32 core, Serial on UART0 and
# the emulator variant (as XtensaRunIT does), merges the flash image and boots it on QEMU with the board's 8 MiB octal PSRAM.
set -eu
sketch="$1"
limit="$2"
name="$(basename "$sketch")"
build=/tmp/juno-build
arduino-cli compile --fqbn arduino:esp32:nano_nora --build-property build.cdc_on_boot=0 \
    --build-property build.variant.path=/harness/variant --build-path "$build" "$sketch" >&2
/harness/merge_flash.sh "$build" "$name" /tmp/juno-flash.bin 16 0x0
exec /benchmark/run-qemu.sh /tmp/juno-flash.bin "$limit" -m 8M -global driver=ssi_psram,property=is_octal,value=true
