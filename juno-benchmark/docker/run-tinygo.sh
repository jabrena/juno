#!/bin/sh
# Usage (inside juno-benchmark/tinygo, with the TinyGo program at /src): run-tinygo.sh <board id> <time limit in seconds>
# Builds the program for the board's chip, with its console on UART0 (the ESP32-S3 target defaults to USB, which QEMU
# does not model; TinyGo's CoreP4X-class target is the ESP32-P4 module), places the image where the boot ROM loads it and boots it on QEMU; the UNO R3 build runs on simavr.
# TinyGo has targets for the UNO R4 WiFi, UNO Q and Pico 2 W, but no emulator models those boards: their build is for the QEMU
# machine with their CPU, with the runtime, pins and targets of tinygo-mps2, copied into TinyGo's own tree.
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$2"
cp -r /src /tmp/project
cd /tmp/project
if [ "$CHIP" = avr ]; then
    tinygo build -target=arduino -opt=2 -o /tmp/tinygo.elf . >&2
    exec /benchmark/run-simavr.sh /tmp/tinygo.elf "$limit"
fi
if [ "$CHIP" = arm ]; then
    case "$MACHINE" in
        mps2-an386) target=mps2-cortex-m4 ;;
        mps2-an505) target=mps2-cortex-m33 ;;
        *) echo "run-tinygo.sh: no TinyGo target for $1" >&2; exit 2 ;;
    esac
    cp -r /benchmark/tinygo-mps2/. "$(tinygo env TINYGOROOT)/"
    tinygo build -target="$target" -opt=2 -o /tmp/tinygo.elf . >&2
    exec /benchmark/run-qemu-arm.sh "$1" /tmp/tinygo.elf "$limit"
fi
target="$CHIP-generic"
[ "$CHIP" != esp32p4 ] || target=esp32p4-module-devkit
tinygo build -target="$target" -serial=uart -opt=2 -o /tmp/tinygo.bin . >&2
python3 /benchmark/pad-flash.py /tmp/tinygo-flash.bin "$FLASH_MIB" "$BOOTLOADER_OFFSET=/tmp/tinygo.bin"
exec /benchmark/run-qemu.sh "$1" /tmp/tinygo-flash.bin "$limit"
