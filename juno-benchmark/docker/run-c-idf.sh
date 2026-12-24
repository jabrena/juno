#!/bin/sh
# Usage (inside juno-benchmark/c-idf, with the C-IDF project mounted at /src): run-c-idf.sh [time limit in seconds]
# Builds the ESP-IDF project for the ESP32-S3, merges a 4 MiB flash image and boots it on QEMU.
set -eu
limit="${1:-600}"
# shellcheck disable=SC1091
. "$IDF_PATH/export.sh" >/dev/null
cp -r /src /tmp/project
cd /tmp/project
idf.py -B /tmp/build set-target esp32s3 >&2
idf.py -B /tmp/build build >&2
cd /tmp/build
python3 -m esptool --chip esp32s3 merge_bin --fill-flash-size 4MB -o /tmp/c-idf-flash.bin @flash_args >&2
exec /harness/run-qemu.sh /tmp/c-idf-flash.bin "$limit"
