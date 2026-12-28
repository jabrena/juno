#!/bin/sh
# Usage: run-arduino.sh <board id> <sketch directory> <time limit in seconds>
# Builds an Arduino sketch (Juno-generated or the C++ reference) with the board's pinned core and Serial on UART0, then
# runs it: an ESP32 board's merged flash image on QEMU (inside the juno-xtensa image), the UNO R3's on simavr (inside
# the benchmark's avr image), a Cortex-M board's on QEMU's machine with that CPU (inside the juno-qemu image).
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$3"
name="$(basename "$2")"
# A writable copy: some boards add an emulator shim to the sketch.
sketch="/tmp/sketch/$name"
mkdir -p /tmp/sketch
cp -r "$2" "$sketch"
for extra in $SKETCH_EXTRA; do
    cp "$extra" "$sketch/"
done
for library in $LIBRARIES; do
    arduino-cli lib install "$library" >&2
done
build=/tmp/arduino-build
# ARDUINO_PROPERTIES is unquoted on purpose: empty, it adds no argument; set, it splits into options and values.
# shellcheck disable=SC2086
arduino-cli compile --fqbn "$FQBN" --build-property build.cdc_on_boot=0 $ARDUINO_PROPERTIES \
    --build-path "$build" "$sketch" >&2
if [ "$CHIP" = avr ]; then
    exec /benchmark/run-simavr.sh "$build/$name.ino.elf" "$limit"
fi
if [ "$CHIP" = arm ]; then
    exec /benchmark/run-qemu-arm.sh "$1" "$build/$name.ino.elf" "$limit"
fi
/harness/merge_flash.sh "$build" "$name" /tmp/arduino-flash.bin "$FLASH_MIB" "$BOOTLOADER_OFFSET"
exec /benchmark/run-qemu.sh "$1" /tmp/arduino-flash.bin "$limit"
