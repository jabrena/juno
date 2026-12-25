#!/bin/sh
# Usage: run.sh <sketch directory>
# Builds the sketch for the UNO R3 with arduino-cli and runs it on simavr, leaving its serial output on stdout.
set -eu
sketch="$1"
name="$(basename "$sketch")"
arduino-cli compile --fqbn arduino:avr:uno --build-path "$sketch-build" "$sketch" >&2
exec timeout 120 /harness/simavr-runner "$sketch-build/$name.ino.elf"
