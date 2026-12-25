#!/bin/sh
# Usage: run.sh <sketch directory> [board id]
# Builds the sketch with arduino-cli for the emulated platform (platform/, installed as juno:emulated) and runs it on
# the QEMU machine with the board's Cortex-M CPU, leaving its serial output on stdout. QEMU models none of the boards
# themselves: the machine shares the board's CPU, not its peripherals, memory map or clock.
set -eu
sketch="$1"
board="${2:-arduino-uno-r4-wifi}"
case "$board" in
    arduino-uno-r4-wifi) machine=mps2-an386 ;;
    arduino-portenta-h7) machine=mps2-an500 ;;
    raspberry-pi-pico-2-w) machine=mps2-an505 ;;
    *)
        echo "run.sh: no Thumb-2 machine for board '$board'" >&2
        exit 2
        ;;
esac
arduino-cli compile --fqbn "juno:emulated:$board" --build-path "$sketch-build" "$sketch" >&2
# -icount ties the virtual clock to the instruction count (16 ns each), so the clock the program reads, SysTick and with
# it every preemption of a threaded program are the same on every run: a failure under preemption reproduces exactly.
exec timeout 60 qemu-system-arm -M "$machine" -display none -monitor none -serial stdio \
    -icount shift=4,align=off,sleep=off -semihosting-config enable=on,target=native \
    -kernel "$sketch-build/$(basename "$sketch").ino.elf" < /dev/null
