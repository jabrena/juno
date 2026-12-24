#!/bin/sh
# Usage (inside juno-benchmark/tinygo, with the TinyGo program at /src): run-tinygo.sh <board id> <time limit in seconds>
# Builds the program for the board's chip, with its console on UART0 (the ESP32-S3 target defaults to USB, which QEMU
# does not model), places the image where the boot ROM loads it and boots it on QEMU; the UNO R3 build runs on simavr.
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
tinygo build -target="$CHIP-generic" -serial=uart -opt=2 -o /tmp/tinygo.bin . >&2
python3 /benchmark/pad-flash.py /tmp/tinygo-flash.bin "$FLASH_MIB" "$BOOTLOADER_OFFSET=/tmp/tinygo.bin"
exec /benchmark/run-qemu.sh "$1" /tmp/tinygo-flash.bin "$limit"
