#!/bin/sh
# Usage (inside juno-benchmark/c-idf, with the C-IDF project at /src): run-c-idf.sh <board id> <time limit in seconds>
# Builds the ESP-IDF project for the board's chip and LED, merges the flash image and boots it on QEMU.
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$2"
# shellcheck disable=SC1091
. "$IDF_PATH/export.sh" >/dev/null
cp -r /src /tmp/project
cd /tmp/project
idf.py -B /tmp/build -DLED_GPIO="$LED_GPIO" set-target "$CHIP" >&2
idf.py -B /tmp/build -DLED_GPIO="$LED_GPIO" build >&2
cd /tmp/build
python3 -m esptool --chip "$CHIP" merge_bin --fill-flash-size "${FLASH_MIB}MB" -o /tmp/c-idf-flash.bin @flash_args >&2
exec /benchmark/run-qemu.sh "$1" /tmp/c-idf-flash.bin "$limit"
