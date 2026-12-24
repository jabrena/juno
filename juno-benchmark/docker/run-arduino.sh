#!/bin/sh
# Usage: run-arduino.sh <board id> <sketch directory> <time limit in seconds>
# Builds an Arduino sketch (Juno-generated or the C++ reference) with the board's pinned core and Serial on UART0, then
# runs it: an ESP32 board's merged flash image on QEMU (inside the juno-xtensa image), the UNO R3's on simavr (inside
# the benchmark's avr image).
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$3"
name="$(basename "$2")"
# A writable copy: some boards add an emulator shim to the sketch.
sketch="/tmp/sketch/$name"
mkdir -p /tmp/sketch
cp -r "$2" "$sketch"
[ -z "$SKETCH_EXTRA" ] || cp "$SKETCH_EXTRA" "$sketch/"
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
if [ -n "$BOOTLOADER_VENDOR" ]; then
    # The other package's prebuilt bootloader for this chip, converted with the board core's esptool.
    packages="${ARDUINO_DIRECTORIES_DATA:-$HOME/.arduino15}/packages"
    elf="$(find "$packages/$BOOTLOADER_VENDOR" -path "*$CHIP*" -name bootloader_qio_80m.elf 2>/dev/null \
        | sort | tail -1)"
    esptool="$(find "$packages" -path '*esptool*' -type f \( -name esptool -o -name esptool.py \) 2>/dev/null \
        | sort | tail -1)"
    if [ -z "$elf" ] || [ -z "$esptool" ]; then
        echo "run-arduino.sh: no $BOOTLOADER_VENDOR bootloader ($elf) or esptool ($esptool) for $CHIP; bootloaders:" >&2
        find "$packages" -name 'bootloader*.elf' -path "*$CHIP*" >&2 || true
        exit 1
    fi
    echo "run-arduino.sh: bootloader from $elf" >&2
    case "$esptool" in *.py) esptool="python3 $esptool" ;; esac
    # shellcheck disable=SC2086
    $esptool --chip "$CHIP" elf2image --flash_mode dio --flash_freq 80m --flash_size "${FLASH_MIB}MB" \
        -o "$build/$name.ino.bootloader.bin" "$elf" >&2
fi
/harness/merge_flash.sh "$build" "$name" /tmp/arduino-flash.bin "$FLASH_MIB" "$BOOTLOADER_OFFSET"
exec /benchmark/run-qemu.sh "$1" /tmp/arduino-flash.bin "$limit"
