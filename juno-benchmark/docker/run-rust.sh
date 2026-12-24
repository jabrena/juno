#!/bin/sh
# Usage (inside juno-benchmark/rust, with the Rust project at /src): run-rust.sh <board id> <time limit in seconds>
# Builds the esp-hal program for the board's chip (Cargo feature and Xtensa target), lets espflash merge the
# bootloader, partition table and application into one flash image, and boots it on QEMU.
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$2"
# The idf-rust image puts the Xtensa GCC linker (xtensa-<chip>-elf-gcc) on the PATH only through export-esp.sh.
# shellcheck disable=SC1091
. "${HOME:-/home/esp}/export-esp.sh"
# esp-hal marks ESP32 images as needing chip revision v3.0, which the second-stage bootloader enforces; QEMU's ESP32
# reports v0.0 ("Factory app partition is not bootable"). The other languages' ESP32 images accept any revision.
export ESP_HAL_CONFIG_MIN_CHIP_REVISION=0
cp -r /src /tmp/project
cd /tmp/project
target="xtensa-$CHIP-none-elf"
cargo build --release --target "$target" --features "$CHIP" >&2
espflash save-image --chip "$CHIP" --merge --flash-size "${FLASH_MIB}mb" \
    "target/$target/release/loop-and-gpio-benchmark" /tmp/rust-flash.bin >&2
exec /benchmark/run-qemu.sh "$1" /tmp/rust-flash.bin "$limit"
