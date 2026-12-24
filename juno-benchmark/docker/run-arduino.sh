#!/bin/sh
# Usage (inside the juno-xtensa image): run-arduino.sh <board id> <sketch directory> <time limit in seconds>
# Builds an Arduino sketch (Juno-generated or the C++ reference) with the board's pinned core, Serial on UART0, merges
# the flash image with the conformance harness's merge_flash.sh and boots it on QEMU.
set -eu
. /benchmark/boards.sh
board_settings "$1"
sketch="$2"
limit="$3"
name="$(basename "$sketch")"
build=/tmp/arduino-build
# ARDUINO_PROPERTIES is unquoted on purpose: empty, it adds no argument; set, it splits into the option and its value.
# shellcheck disable=SC2086
arduino-cli compile --fqbn "$FQBN" --build-property build.cdc_on_boot=0 $ARDUINO_PROPERTIES \
    --build-path "$build" "$sketch" >&2
/harness/merge_flash.sh "$build" "$name" /tmp/arduino-flash.bin "$FLASH_MIB" "$BOOTLOADER_OFFSET"
exec /benchmark/run-qemu.sh "$1" /tmp/arduino-flash.bin "$limit"
