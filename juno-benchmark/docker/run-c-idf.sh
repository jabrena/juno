#!/bin/sh
# Usage (inside juno-benchmark/c-idf, with the C-IDF project at /src): run-c-idf.sh <board id> <time limit in seconds>
# Builds the ESP-IDF project for the board's chip and LED, merges the flash image and boots it on QEMU.
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$2"
# QEMU emulates a revision 3 ESP32-P4, which ESP-IDF v5.5 rejects: that chip has a later release of its own.
if [ "$CHIP" = esp32p4 ]; then
    export IDF_PATH="$IDF_P4_PATH" IDF_TOOLS_PATH="$IDF_P4_TOOLS_PATH"
fi
# shellcheck disable=SC1091
. "$IDF_PATH/export.sh" >/dev/null
cp -r /src /tmp/project
cd /tmp/project
idf.py -B /tmp/build -DLED_GPIO="$LED_GPIO" set-target "$CHIP" >&2
idf.py -B /tmp/build -DLED_GPIO="$LED_GPIO" build >&2
cd /tmp/build
python3 -m esptool --chip "$CHIP" merge_bin --fill-flash-size "${FLASH_MIB}MB" -o /tmp/c-idf-flash.bin @flash_args >&2
exec /benchmark/run-qemu.sh "$1" /tmp/c-idf-flash.bin "$limit"
